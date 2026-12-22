package cn.studyroom;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class ReservationService {
    record ReservationView(long id, String roomName, String seatCode, long openSlotId,
                           LocalDate serviceDate, String slotLabel, LocalTime startTime, LocalTime endTime,
                           ReservationStatus status, LocalDateTime createdAt, LocalDateTime checkInOpensAt,
                           LocalDateTime checkInDeadline, LocalDateTime endsAt, LocalDateTime checkedInAt,
                           LocalDateTime cancelledAt, LocalDateTime expiredAt, LocalDateTime completedAt,
                           String studentName, String username, boolean canCheckIn, boolean canCancel) {}

    record PageView(List<ReservationView> content, long totalElements, int totalPages, int page, int size) {}

    record Statistics(long reservationCount, long checkInCount, long expiredCount, Double checkInRate,
                      Map<ReservationStatus, Long> countsByStatus) {}

    private final Reservations reservations;
    private final Occupancies occupancies;
    private final OpenSlots openSlots;
    private final Seats seats;
    private final Accounts accounts;
    private final CatalogService catalog;
    private final BookingRules rules;
    private final Clock clock;

    ReservationService(Reservations reservations, Occupancies occupancies, OpenSlots openSlots,
                       Seats seats, Accounts accounts, CatalogService catalog, BookingRules rules, Clock clock) {
        this.reservations = reservations;
        this.occupancies = occupancies;
        this.openSlots = openSlots;
        this.seats = seats;
        this.accounts = accounts;
        this.catalog = catalog;
        this.rules = rules;
        this.clock = clock;
    }

    @Transactional
    ReservationView create(String username, long openSlotId, long seatId) {
        long roomId = openSlots.findRoomId(openSlotId).orElseThrow(() -> ApiError.missing("开放安排不存在"));
        catalog.lockRoom(roomId);
        RoomOpenSlot slot = catalog.openSlot(openSlotId);
        LocalDateTime now = BookingRules.now(clock);
        if (!rules.bookable(slot, now)) {
            throw ApiError.conflict("BOOKING_CLOSED", "该时段当前不可预约");
        }
        Seat seat = seats.findByIdAndRoomId(seatId, roomId).orElseThrow(() -> ApiError.missing("该自习室没有此座位"));
        if (!seat.enabled) {
            throw ApiError.conflict("SEAT_DISABLED", "该座位已停用");
        }
        var reservation = reservations.save(new Reservation(account(username), seat, slot, now, rules));
        occupancies.saveAndFlush(new SeatOccupancy(reservation));
        return view(reservation, false, now);
    }

    PageView mine(String username, ReservationStatus status, int page, int size) {
        return page(reservations.findForStudent(account(username).id, status, pageRequest(page, size)), false);
    }

    @Transactional
    ReservationView checkIn(String username, long id) {
        Reservation reservation = lockOwned(username, id);
        LocalDateTime now = BookingRules.now(clock);
        requirePending(reservation, now);
        if (now.isBefore(reservation.checkInOpensAt)) {
            throw ApiError.conflict("CHECK_IN_TOO_EARLY", "尚未到签到时间");
        }
        requireChanged(reservations.checkIn(id, now));
        return detailed(id, now);
    }

    @Transactional
    ReservationView cancel(String username, long id) {
        Reservation reservation = lockOwned(username, id);
        LocalDateTime now = BookingRules.now(clock);
        requirePending(reservation, now);
        requireChanged(reservations.cancel(id, now));
        occupancies.release(id);
        return detailed(id, now);
    }

    PageView adminList(Long roomId, LocalDate from, LocalDate to, ReservationStatus status, int page, int size) {
        requireDateRange(from, to);
        return page(reservations.findForAdmin(roomId, from, to, status, pageRequest(page, size)), true);
    }

    Statistics statistics(Long roomId, LocalDate from, LocalDate to) {
        requireDateRange(from, to);
        var counts = new java.util.EnumMap<ReservationStatus, Long>(ReservationStatus.class);
        for (var status : ReservationStatus.values()) counts.put(status, 0L);
        for (var row : reservations.countByStatus(roomId, from, to)) counts.put(row.getStatus(), row.getTotal());
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long attended = counts.get(ReservationStatus.CHECKED_IN) + counts.get(ReservationStatus.COMPLETED);
        long expired = counts.get(ReservationStatus.EXPIRED);
        Double rate = attended + expired == 0 ? null : (double) attended / (attended + expired);
        return new Statistics(total, attended, expired, rate, counts);
    }

    private Reservation lockOwned(String username, long id) {
        return reservations.lockOwned(id, account(username).id).orElseThrow(() -> ApiError.missing("预约不存在"));
    }

    private Account account(String username) {
        return accounts.findByUsername(username).orElseThrow(() -> ApiError.missing("账号不存在"));
    }

    private void requirePending(Reservation reservation, LocalDateTime now) {
        if (reservation.status != ReservationStatus.PENDING) {
            throw ApiError.conflict("STATUS_CHANGED", "预约状态已变化，请刷新后查看");
        }
        if (!now.isBefore(reservation.checkInDeadline)) {
            throw ApiError.conflict("CHECK_IN_DEADLINE_PASSED", "已过签到截止时间");
        }
    }

    private void requireChanged(int changed) {
        if (changed != 1) throw ApiError.conflict("STATUS_CHANGED", "预约状态已变化，请刷新后查看");
    }

    private ReservationView detailed(long id, LocalDateTime now) {
        return view(reservations.findDetailedById(id).orElseThrow(), false, now);
    }

    private PageView page(Page<Reservation> page, boolean admin) {
        LocalDateTime now = BookingRules.now(clock);
        return new PageView(page.getContent().stream().map(row -> view(row, admin, now)).toList(),
            page.getTotalElements(), page.getTotalPages(), page.getNumber(), page.getSize());
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw ApiError.invalid("页码需为非负整数，每页支持 1–100 条");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private void requireDateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) throw ApiError.invalid("起始日期不能晚于结束日期");
    }

    private ReservationView view(Reservation row, boolean admin, LocalDateTime now) {
        RoomOpenSlot open = row.openSlot;
        boolean canCancel = row.status == ReservationStatus.PENDING && now.isBefore(row.checkInDeadline);
        return new ReservationView(row.id, open.room.name, row.seat.seatCode, open.id, open.serviceDate,
            open.slot.label, open.slot.startTime, open.slot.endTime, row.status, row.createdAt, row.checkInOpensAt,
            row.checkInDeadline, row.endsAt, row.checkedInAt, row.cancelledAt, row.expiredAt, row.completedAt,
            admin ? row.student.displayName : null, admin ? row.student.username : null,
            canCancel && !now.isBefore(row.checkInOpensAt), canCancel);
    }
}
