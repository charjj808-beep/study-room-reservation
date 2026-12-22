package cn.studyroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:mysql://${DB_HOST:127.0.0.1}:${DB_PORT:3307}/study_room_test?connectionTimeZone=Asia/Shanghai",
    "studyroom.demo=true",
    "studyroom.cleanup-delay-ms=3600000"
})
@EnabledIfEnvironmentVariable(named = "STUDYROOM_MYSQL_TEST", matches = "true")
class MySqlAcceptanceTest {
    static final LocalDate DAY = LocalDate.of(2030, 4, 10);
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String STUDENT_PASSWORD = UUID.randomUUID().toString();
    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void demoPasswords(DynamicPropertyRegistry properties) {
        properties.add("studyroom.demo-student-password", () -> STUDENT_PASSWORD);
        properties.add("studyroom.demo-admin-password", () -> ADMIN_PASSWORD);
    }

    @BeforeAll
    static void refreshTestAccountPasswords(@Autowired JdbcTemplate db, @Autowired PasswordEncoder encoder) {
        db.update("update user_account set password_hash = ? where username in ('student1', 'student2')",
            encoder.encode(STUDENT_PASSWORD));
        db.update("update user_account set password_hash = ? where username = 'admin'", encoder.encode(ADMIN_PASSWORD));
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired ReservationCleanup cleanup;
    @Autowired TestClock clock;

    private long a;
    private long b;
    private long aFirst;
    private long bFirst;
    private long aSeat;
    private long bSeat;

    @BeforeEach
    void cleanReservations() {
        clock.at(7, 40);
        db.update("delete from seat_occupancy");
        db.update("delete from reservation");
        a = id("select id from study_room where room_code = 'A101'");
        b = id("select id from study_room where room_code = 'B201'");
        db.update("update study_room set enabled = true where id in (?, ?)", a, b);
        db.update("update seat set enabled = true where room_id in (?, ?)", a, b);
        db.update("update room_open_slot set status = 'OPEN' where room_id in (?, ?)", a, b);
        aFirst = openId(a, DAY, "08:00:00");
        bFirst = openId(b, DAY, "08:00:00");
        aSeat = seatId(a, "A01");
        bSeat = seatId(b, "A01");
    }

    @Test
    void sessionsRolesCsrfAndOwnership() throws Exception {
        Client guest = new Client();
        expect(guest.get("/rooms"), 401, "UNAUTHENTICATED");
        expect(guest.send("POST", "/auth/login", "username=student1&password=" + STUDENT_PASSWORD,
            "application/x-www-form-urlencoded", false), 403, "CSRF_INVALID");
        Client student = signIn("student1");
        var me = expect(student.get("/auth/me"), 200, null);
        assertThat(me.get("role").asString()).isEqualTo("STUDENT");
        var rooms = expect(student.get("/rooms"), 200, null);
        assertThat(rooms).anySatisfy(room -> {
            assertThat(room.get("roomCode").asString()).isEqualTo("A101");
            assertThat(room.get("name").asString()).isEqualTo("桦苑4栋学习空间");
            assertThat(room.get("location").asString()).isEqualTo("呈贡校区");
        });
        assertThat(rooms).anySatisfy(room -> {
            assertThat(room.get("roomCode").asString()).isEqualTo("B201");
            assertThat(room.get("name").asString()).isEqualTo("鼎鑫公寓3栋自习室");
            assertThat(room.get("location").asString()).isEqualTo("东陆校区");
        });
        expect(student.get("/admin/rooms"), 403, "FORBIDDEN");
        expect(student.send("POST", "/reservations", "{}", "application/json", false), 403, "CSRF_INVALID");
        var reservation = expect(student.book(aFirst, aSeat), 201, null);
        long id = reservation.get("id").asLong();
        Client other = signIn("student2");
        expect(other.post("/reservations/" + id + "/cancel", null), 404, "NOT_FOUND");
        expect(other.post("/reservations/" + id + "/check-in", null), 404, "NOT_FOUND");
        assertThat(expect(other.get("/reservations/me"), 200, null).get("totalElements").asLong()).isZero();
        assertThat(expect(student.get("/reservations/me?size=1"), 200, null).get("totalElements").asLong()).isOne();
        Client admin = signIn("admin");
        expect(admin.get("/rooms"), 403, "FORBIDDEN");
        expect(student.post("/auth/logout", null), 204, null);
        expect(student.get("/auth/me"), 401, "UNAUTHENTICATED");
        guest.readCsrf();
        expect(guest.post("/auth/logout", null), 401, "UNAUTHENTICATED");
    }

    @Test
    void twentyRequestsForOneOfFiftySeatsCommitExactlyOnce() throws Exception {
        Client first = signIn("student1");
        Client second = signIn("student2");
        JsonNode map = expect(first.get("/open-slots/" + aFirst + "/seats"), 200, null);
        assertThat(map.size()).isEqualTo(50);
        assertThat(map.get(0).has("userId")).isFalse();
        var calls = IntStream.range(0, 20)
            .<Callable<Reply>>mapToObj(i -> () -> (i % 2 == 0 ? first : second).book(aFirst, aSeat)).toList();
        var start = System.nanoTime();
        var results = race(calls);
        long successes = results.stream().filter(reply -> reply.status == 201).count();
        assertThat(successes).isOne();
        assertThat(results.stream().filter(reply -> reply.status != 201).toList()).allSatisfy(reply ->
            expect(reply, 409, "SEAT_TAKEN"));
        assertThat(count("reservation")).isOne();
        assertThat(count("seat_occupancy")).isOne();
        long[] times = results.stream().mapToLong(Reply::durationMs).sorted().toArray();
        System.out.printf("20 requests / 50 seats: success=%d conflicts=%d wall=%dms p50=%dms p95=%dms max=%dms%n",
            successes, results.size() - successes, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
            times[9], times[18], times[19]);
    }

    @Test
    void acrossRoomsSameSlotConflictsAndCancellationReleasesSeat() throws Exception {
        Client student = signIn("student1");
        Client other = signIn("student2");
        List<Reply> results = race(List.of(() -> student.book(aFirst, aSeat), () -> student.book(bFirst, bSeat)));
        assertThat(results.stream().map(Reply::status).toList()).containsExactlyInAnyOrder(201, 409);
        var winner = results.get(0).status == 201 ? results.get(0) : results.get(1);
        var loser = results.get(0).status == 409 ? results.get(0) : results.get(1);
        expect(loser, 409, "STUDENT_SLOT_TAKEN");
        assertThat(count("reservation")).isOne();
        assertThat(count("seat_occupancy")).isOne();

        long winningOpen = winner.body.get("openSlotId").asLong();
        long winningSeat = winningOpen == aFirst ? aSeat : bSeat;
        long reservationId = winner.body.get("id").asLong();
        expect(student.post("/reservations/" + reservationId + "/cancel", null), 200, null);
        assertThat(id("select count(*) from seat_occupancy where reservation_id = ?", reservationId)).isZero();
        expect(other.book(winningOpen, winningSeat), 201, null);
        expect(student.book(openId(a, DAY, "10:00:00"), aSeat), 201, null);
        expect(student.book(openId(a, DAY.plusDays(1), "10:00:00"), aSeat), 201, null);
        assertThat(expect(student.get("/reservations/me?status=CANCELLED"), 200, null).get("totalElements").asLong()).isOne();
    }

    @Test
    void cutoffAndTimeTransitionsHoldAtExactBoundaries() throws Exception {
        Client first = signIn("student1");
        Client second = signIn("student2");
        long firstId = expect(first.book(aFirst, aSeat), 201, null).get("id").asLong();
        clock.at(7, 49);
        expect(first.post("/reservations/" + firstId + "/check-in", null), 409, "CHECK_IN_TOO_EARLY");
        clock.at(7, 50);
        var early = race(List.<Callable<Reply>>of(this::firstReplyAfterSweep,
            () -> first.post("/reservations/" + firstId + "/check-in", null)));
        expect(early.get(1), 200, null);
        assertReservation(firstId, "CHECKED_IN", 1);
        expect(second.book(aFirst, aSeat), 409, "SEAT_TAKEN");
        long secondId = expect(second.book(aFirst, seatId(a, "A02")), 201, null).get("id").asLong();
        clock.at(8, 10);
        var replies = race(List.<Callable<Reply>>of(this::firstReplyAfterSweep,
            () -> second.post("/reservations/" + secondId + "/check-in", null)));
        expect(replies.get(1), 409, null);
        assertThat(replies.get(1).body.get("code").asString()).isIn("STATUS_CHANGED", "CHECK_IN_DEADLINE_PASSED");
        assertReservation(secondId, "EXPIRED", 0);
        assertReservation(firstId, "CHECKED_IN", 1);
        JsonNode late = expect(second.book(aFirst, seatId(a, "A02")), 201, null);
        assertThat(late.get("checkInDeadline").asString()).startsWith(DAY + "T08:15");
        clock.at(8, 15);
        expect(second.post("/reservations/" + late.get("id").asLong() + "/cancel", null), 409, "CHECK_IN_DEADLINE_PASSED");
        cleanup.sweep();
        cleanup.sweep();
        assertReservation(late.get("id").asLong(), "EXPIRED", 0);
        clock.at(9, 45);
        expect(second.book(aFirst, seatId(a, "A03")), 409, "BOOKING_CLOSED");
        clock.at(10, 0);
        cleanup.sweep();
        cleanup.sweep();
        assertReservation(firstId, "COMPLETED", 0);
        assertThat(count("seat_occupancy")).isZero();
    }

    @Test
    void closeAndBookCannotBothWinAndActiveReservationsBlockDeactivation() throws Exception {
        Client admin = signIn("admin");
        Client student = signIn("student1");
        List<Reply> results = race(List.of(
            () -> admin.patch("/admin/open-slots/" + aFirst, Map.of("status", "CLOSED")),
            () -> student.book(aFirst, aSeat)));
        var close = results.get(0);
        var book = results.get(1);
        if (close.status == 200) {
            expect(book, 409, "BOOKING_CLOSED");
            assertThat(count("reservation")).isZero();
            expect(student.get("/open-slots/" + aFirst + "/seats"), 404, "NOT_FOUND");
            expect(admin.patch("/admin/open-slots/" + aFirst, Map.of("status", "OPEN")), 200, null);
            book = student.book(aFirst, aSeat);
        } else {
            expect(close, 409, "ACTIVE_RESERVATIONS");
        }
        expect(book, 201, null);
        expect(admin.patch("/admin/rooms/" + a, Map.of("enabled", false)), 409, "ACTIVE_RESERVATIONS");
        expect(admin.patch("/admin/seats/" + aSeat, Map.of("enabled", false)), 409, "ACTIVE_RESERVATIONS");
        expect(admin.patch("/admin/seats/" + seatId(a, "A02"), Map.of("enabled", false)), 200, null);
        assertThat(expect(student.get("/open-slots/" + aFirst + "/seats"), 200, null).size()).isEqualTo(49);
    }

    @Test
    void publishesAndReopensAnArrangementWithInputValidation() throws Exception {
        Client admin = signIn("admin");
        Client student = signIn("student1");
        long room = expect(admin.post("/admin/rooms", Map.of("roomCode", "T" + System.nanoTime(), "name", "测试室",
            "location", "测试楼")), 201, null).get("id").asLong();
        expect(admin.post("/admin/rooms/" + room + "/seats", Map.of("seatCode", "X1", "rowNo", 0, "columnNo", 1)),
            400, "INVALID_INPUT");
        expect(admin.post("/admin/rooms/" + room + "/seats", Map.of("seatCode", "X1", "rowNo", 1, "columnNo", 1)), 201, null);
        expect(admin.post("/admin/rooms/" + room + "/seats", Map.of("seatCode", "X2", "rowNo", 1, "columnNo", 1)),
            409, "SEAT_POSITION_EXISTS");
        String query = "/rooms/" + room + "/open-slots?date=" + DAY;
        assertThat(expect(student.get(query), 200, null).size()).isZero();
        long fixedTime = id("select id from time_slot where start_time = '08:00:00'");
        var input = Map.of("roomId", room, "serviceDate", DAY.toString(), "slotId", fixedTime);
        long open = expect(admin.post("/admin/open-slots", input), 201, null).get("id").asLong();
        assertThat(expect(student.get(query), 200, null).size()).isOne();
        expect(admin.patch("/admin/open-slots/" + open, Map.of("status", "CLOSED")), 200, null);
        assertThat(expect(student.get(query), 200, null).size()).isZero();
        assertThat(expect(admin.post("/admin/open-slots", input), 201, null).get("id").asLong()).isEqualTo(open);
        assertThat(expect(student.get(query), 200, null).size()).isOne();
    }

    @Test
    void statisticsUseServiceDateAndExcludeCancelledAndPendingFromRate() throws Exception {
        Client first = signIn("student1");
        Client second = signIn("student2");
        Client admin = signIn("admin");
        long completed = expect(first.book(aFirst, aSeat), 201, null).get("id").asLong();
        expect(second.book(aFirst, seatId(a, "A02")), 201, null);
        clock.at(7, 50);
        expect(first.post("/reservations/" + completed + "/check-in", null), 200, null);
        long midday = openId(a, DAY, "10:00:00");
        long cancelled = expect(second.book(midday, aSeat), 201, null).get("id").asLong();
        expect(second.post("/reservations/" + cancelled + "/cancel", null), 200, null);
        long checkedIn = expect(first.book(midday, aSeat), 201, null).get("id").asLong();
        expect(second.book(openId(a, DAY, "14:00:00"), aSeat), 201, null);
        clock.at(10, 0);
        expect(first.post("/reservations/" + checkedIn + "/check-in", null), 200, null);
        cleanup.sweep();

        String range = "?roomId=" + a + "&fromDate=" + DAY + "&toDate=" + DAY;
        var totals = expect(admin.get("/admin/statistics" + range), 200, null);
        assertThat(totals.get("reservationCount").asLong()).isEqualTo(5);
        assertThat(totals.get("checkInCount").asLong()).isEqualTo(2);
        assertThat(totals.get("expiredCount").asLong()).isOne();
        assertThat(totals.get("checkInRate").asDouble()).isEqualTo(2.0 / 3.0);
        for (ReservationStatus status : ReservationStatus.values()) {
            assertThat(totals.get("countsByStatus").get(status.name()).asLong()).isOne();
        }
        var page = expect(admin.get("/admin/reservations" + range + "&status=COMPLETED&size=1"), 200, null);
        assertThat(page.get("totalElements").asLong()).isOne();
        assertThat(page.get("content").get(0).get("username").asString()).isEqualTo("student1");
        String empty = "?roomId=" + a + "&fromDate=" + DAY.minusDays(1) + "&toDate=" + DAY.minusDays(1);
        assertThat(expect(admin.get("/admin/statistics" + empty), 200, null).get("checkInRate").isNull()).isTrue();
    }

    private Reply firstReplyAfterSweep() {
        cleanup.sweep();
        return new Reply(204, null, 0);
    }

    private void assertReservation(long id, String status, int occupancy) {
        assertThat(db.queryForObject("select status from reservation where id = ?", String.class, id)).isEqualTo(status);
        assertThat(id("select count(*) from seat_occupancy where reservation_id = ?", id)).isEqualTo(occupancy);
    }

    private Client signIn(String name) throws Exception {
        Client client = new Client();
        client.readCsrf();
        var password = name.equals("admin") ? ADMIN_PASSWORD : STUDENT_PASSWORD;
        expect(client.send("POST", "/auth/login", "username=" + name + "&password=" + password,
            "application/x-www-form-urlencoded", true), 200, null);
        client.readCsrf();
        return client;
    }

    private JsonNode expect(Reply reply, int status, String code) {
        assertThat(reply.status).as("response %s", reply.body).isEqualTo(status);
        if (code != null) assertThat(reply.body.get("code").asString()).isEqualTo(code);
        return reply.body;
    }

    private long openId(long room, LocalDate day, String start) {
        return id("""
            select o.id from room_open_slot o join time_slot t on t.id = o.slot_id
            where o.room_id = ? and o.service_date = ? and t.start_time = ?
            """, room, day, start);
    }

    private long seatId(long room, String code) {
        return id("select id from seat where room_id = ? and seat_code = ?", room, code);
    }

    private long id(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    private long count(String table) {
        return id("select count(*) from " + table);
    }

    private <T> List<T> race(List<Callable<T>> actions) throws Exception {
        var pool = Executors.newFixedThreadPool(actions.size());
        var ready = new CountDownLatch(actions.size());
        var go = new CountDownLatch(1);
        try {
            var pending = actions.stream().map(action -> pool.submit(() -> {
                ready.countDown();
                go.await();
                return action.call();
            })).toList();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (var future : pending) results.add(future.get(20, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    record Reply(int status, JsonNode body, long durationMs) {}

    private class Client {
        private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        private String csrfName;
        private String csrfToken;

        void readCsrf() throws Exception {
            JsonNode csrf = expect(get("/auth/csrf"), 200, null);
            csrfName = csrf.get("headerName").asString();
            csrfToken = csrf.get("token").asString();
        }

        Reply get(String path) throws Exception {
            return send("GET", path, null, null, false);
        }

        Reply book(long openSlot, long seat) throws Exception {
            return post("/reservations", Map.of("openSlotId", openSlot, "seatId", seat));
        }

        Reply post(String path, Map<String, ?> body) throws Exception {
            return send("POST", path, body == null ? null : json.writeValueAsString(body), "application/json", true);
        }

        Reply patch(String path, Map<String, ?> body) throws Exception {
            return send("PATCH", path, json.writeValueAsString(body), "application/json", true);
        }

        Reply send(String method, String path, String body, String contentType, boolean useCsrf) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api" + path))
                .timeout(Duration.ofSeconds(15))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            if (contentType != null) request.header("Content-Type", contentType);
            if (useCsrf) request.header(csrfName, csrfToken);
            var start = System.nanoTime();
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            var parsed = response.body().isBlank() ? null : json.readTree(response.body());
            return new Reply(response.statusCode(), parsed, ms);
        }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    static class TestClock extends Clock {
        private final AtomicReference<Clock> delegate = new AtomicReference<>(
            Clock.fixed(DAY.atTime(7, 40).atZone(ZONE).toInstant(), ZONE));

        void at(int hour, int minute) {
            delegate.set(Clock.fixed(LocalDateTime.of(DAY, java.time.LocalTime.of(hour, minute)).atZone(ZONE).toInstant(), ZONE));
        }

        @Override public ZoneId getZone() { return ZONE; }
        @Override public Clock withZone(ZoneId zone) { return delegate.get().withZone(zone); }
        @Override public Instant instant() { return delegate.get().instant(); }
    }
}
