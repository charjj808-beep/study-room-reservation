package cn.studyroom;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "studyroom.demo", havingValue = "true")
class DemoData implements ApplicationRunner {
    private final Accounts accounts;
    private final Rooms rooms;
    private final Seats seats;
    private final TimeSlots timeSlots;
    private final OpenSlots openSlots;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final BookingRules rules;
    private final String studentPassword;
    private final String adminPassword;

    DemoData(Accounts accounts, Rooms rooms, Seats seats, TimeSlots timeSlots, OpenSlots openSlots,
             PasswordEncoder passwords, Clock clock, BookingRules rules,
             @Value("${studyroom.demo-student-password:}") String studentPassword,
             @Value("${studyroom.demo-admin-password:}") String adminPassword) {
        this.accounts = accounts;
        this.rooms = rooms;
        this.seats = seats;
        this.timeSlots = timeSlots;
        this.openSlots = openSlots;
        this.passwords = passwords;
        this.clock = clock;
        this.rules = rules;
        this.studentPassword = studentPassword;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        account("student1", "林晓", studentPassword, Role.STUDENT, "STUDYROOM_DEMO_STUDENT_PASSWORD");
        account("student2", "周宁", studentPassword, Role.STUDENT, "STUDYROOM_DEMO_STUDENT_PASSWORD");
        account("admin", "值班管理员", adminPassword, Role.ADMIN, "STUDYROOM_DEMO_ADMIN_PASSWORD");
        room("A101", "桦苑4栋学习空间", "呈贡校区", 5, 10);
        room("B201", "鼎鑫公寓3栋自习室", "东陆校区", 4, 6);
    }

    private void account(String username, String name, String password, Role role, String setting) {
        if (accounts.findByUsername(username).isEmpty()) {
            if (password.isBlank()) {
                throw new IllegalStateException("Set " + setting + " before creating demo account " + username);
            }
            accounts.save(new Account(username, passwords.encode(password), name, role));
        }
    }

    private void room(String code, String name, String location, int rows, int columns) {
        var existing = rooms.findByRoomCode(code);
        StudyRoom room = existing.orElseGet(() -> addRoom(code, name, location, rows, columns));
        room = rooms.lockById(room.id).orElseThrow();
        if (!room.enabled) return;
        var today = LocalDate.now(clock);
        for (var slot : timeSlots.findAllByOrderByStartTime()) {
            for (int offset = 0; offset <= rules.bookAheadDays(); offset++) {
                var date = today.plusDays(offset);
                if (openSlots.findByRoomIdAndServiceDateAndSlotId(room.id, date, slot.id).isEmpty()) {
                    openSlots.save(new RoomOpenSlot(room, date, slot));
                }
            }
        }
    }

    private StudyRoom addRoom(String code, String name, String location, int rows, int columns) {
        StudyRoom room = rooms.save(new StudyRoom(code, name, location));
        for (int row = 1; row <= rows; row++) {
            for (int column = 1; column <= columns; column++) {
                String seatCode = "%c%02d".formatted('A' + row - 1, column);
                seats.save(new Seat(room, seatCode, row, column));
            }
        }
        return room;
    }
}
