package cn.studyroom;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CatalogService {
    record RoomView(long id, String roomCode, String name, String location, boolean enabled) {
        static RoomView of(StudyRoom room) {
            return new RoomView(room.id, room.roomCode, room.name, room.location, room.enabled);
        }
    }

    record SeatView(long id, String seatCode, int rowNo, int columnNo, boolean enabled) {
        static SeatView of(Seat seat) {
            return new SeatView(seat.id, seat.seatCode, seat.rowNo, seat.columnNo, seat.enabled);
        }
    }

    record AvailableSeat(long id, String seatCode, int rowNo, int columnNo, boolean available) {}

    record TimeSlotView(long id, String label, LocalTime startTime, LocalTime endTime) {
        static TimeSlotView of(TimeSlot slot) {
            return new TimeSlotView(slot.id, slot.label, slot.startTime, slot.endTime);
        }
    }

    record OpenSlotView(long id, long roomId, String roomName, LocalDate serviceDate,
                        long slotId, String label, LocalTime startTime, LocalTime endTime,
                        OpenStatus status, boolean bookable) {}

    private final Rooms rooms;
    private final Seats seats;
    private final TimeSlots timeSlots;
    private final OpenSlots openSlots;
    private final Reservations reservations;
    private final Occupancies occupancies;
    private final BookingRules rules;
    private final Clock clock;

    CatalogService(Rooms rooms, Seats seats, TimeSlots timeSlots, OpenSlots openSlots,
                   Reservations reservations, Occupancies occupancies, BookingRules rules, Clock clock) {
        this.rooms = rooms;
        this.seats = seats;
        this.timeSlots = timeSlots;
        this.openSlots = openSlots;
        this.reservations = reservations;
        this.occupancies = occupancies;
        this.rules = rules;
        this.clock = clock;
    }

    List<RoomView> rooms(boolean admin) {
        var list = admin ? rooms.findAllByOrderByRoomCode() : rooms.findByEnabledTrueOrderByRoomCode();
        return list.stream().map(RoomView::of).toList();
    }

    List<OpenSlotView> studentOpenSlots(long roomId, LocalDate date) {
        var room = room(roomId);
        if (!room.enabled) {
            throw ApiError.missing("自习室不存在或已停用");
        }
        if (!rules.dateAllowed(date, LocalDate.now(clock))) {
            throw ApiError.invalid("请选择今天起 " + (rules.bookAheadDays() + 1) + " 天内的日期");
        }
        return openSlots.findByRoomIdAndServiceDateAndStatusOrderBySlotStartTime(roomId, date, OpenStatus.OPEN)
            .stream().map(this::view).toList();
    }

    List<AvailableSeat> availableSeats(long openSlotId) {
        var slot = openSlot(openSlotId);
        if (!slot.room.enabled || slot.status != OpenStatus.OPEN
            || !rules.dateAllowed(slot.serviceDate, LocalDate.now(clock))) {
            throw ApiError.missing("开放安排不存在或当前不可查看");
        }
        boolean bookable = rules.bookable(slot, BookingRules.now(clock));
        var occupied = occupancies.occupiedSeatIds(openSlotId);
        return seats.findByRoomIdAndEnabledTrueOrderByRowNoAscColumnNoAsc(slot.room.id).stream()
            .map(seat -> new AvailableSeat(seat.id, seat.seatCode, seat.rowNo, seat.columnNo,
                                           bookable && !occupied.contains(seat.id)))
            .toList();
    }

    List<SeatView> roomSeats(long roomId) {
        room(roomId);
        return seats.findByRoomIdOrderByRowNoAscColumnNoAsc(roomId).stream().map(SeatView::of).toList();
    }

    List<TimeSlotView> timeSlots() {
        return timeSlots.findAllByOrderByStartTime().stream().map(TimeSlotView::of).toList();
    }

    List<OpenSlotView> adminOpenSlots(LocalDate date, Long roomId) {
        return openSlots.findForAdmin(date, roomId).stream().map(this::view).toList();
    }

    @Transactional
    RoomView addRoom(String code, String name, String location) {
        return RoomView.of(rooms.saveAndFlush(new StudyRoom(code.trim(), name.trim(), location.trim())));
    }

    @Transactional
    RoomView changeRoom(long id, String name, String location, Boolean enabled) {
        StudyRoom room = lockRoom(id);
        if (Boolean.FALSE.equals(enabled) && room.enabled) {
            requireNoActiveReservation(id, null, null);
        }
        if (name != null) room.name = required(name);
        if (location != null) room.location = required(location);
        if (enabled != null) room.enabled = enabled;
        return RoomView.of(room);
    }

    @Transactional
    SeatView addSeat(long roomId, String code, int row, int column) {
        var room = lockRoom(roomId);
        return SeatView.of(seats.saveAndFlush(new Seat(room, code.trim(), row, column)));
    }

    @Transactional
    SeatView changeSeat(long id, String code, Integer row, Integer column, Boolean enabled) {
        long roomId = seats.findRoomId(id).orElseThrow(() -> ApiError.missing("座位不存在"));
        lockRoom(roomId);
        Seat seat = seats.findById(id).orElseThrow(() -> ApiError.missing("座位不存在"));
        if (Boolean.FALSE.equals(enabled) && seat.enabled) {
            requireNoActiveReservation(roomId, id, null);
        }
        if (code != null) seat.seatCode = required(code);
        if (row != null) seat.rowNo = row;
        if (column != null) seat.columnNo = column;
        if (enabled != null) seat.enabled = enabled;
        seats.flush();
        return SeatView.of(seat);
    }

    @Transactional
    OpenSlotView publish(long roomId, LocalDate date, long slotId) {
        StudyRoom room = lockRoom(roomId);
        TimeSlot slot = timeSlots.findById(slotId).orElseThrow(() -> ApiError.missing("固定时段不存在"));
        requirePublishable(room, date.atTime(slot.endTime));
        // Load an existing arrangement with its associations initialized for the response.
        var existing = openSlots.findByRoomIdAndServiceDateAndSlotId(roomId, date, slotId);
        if (existing.isPresent()) {
            var arrangement = openSlot(existing.get().id);
            arrangement.status = OpenStatus.OPEN;
            return view(arrangement);
        }
        return view(openSlots.save(new RoomOpenSlot(room, date, slot)));
    }

    @Transactional
    OpenSlotView changeOpenSlot(long id, OpenStatus status) {
        long roomId = openSlots.findRoomId(id).orElseThrow(() -> ApiError.missing("开放安排不存在"));
        lockRoom(roomId);
        var arrangement = openSlot(id);
        if (arrangement.status != status) {
            if (status == OpenStatus.CLOSED) {
                requireNoActiveReservation(roomId, null, id);
            } else {
                requirePublishable(arrangement.room, arrangement.endsAt());
            }
            arrangement.status = status;
        }
        return view(arrangement);
    }

    StudyRoom lockRoom(long id) {
        return rooms.lockById(id).orElseThrow(() -> ApiError.missing("自习室不存在"));
    }

    RoomOpenSlot openSlot(long id) {
        return openSlots.findDetailedById(id).orElseThrow(() -> ApiError.missing("开放安排不存在"));
    }

    private StudyRoom room(long id) {
        return rooms.findById(id).orElseThrow(() -> ApiError.missing("自习室不存在"));
    }

    private void requireNoActiveReservation(long roomId, Long seatId, Long slotId) {
        if (reservations.countActive(roomId, seatId, slotId, BookingRules.now(clock)) > 0) {
            throw ApiError.conflict("ACTIVE_RESERVATIONS", "该范围内还有有效预约，暂时无法停用或关闭");
        }
    }

    private void requirePublishable(StudyRoom room, java.time.LocalDateTime endsAt) {
        if (!room.enabled || !endsAt.isAfter(BookingRules.now(clock))) {
            throw ApiError.conflict("OPEN_SLOT_UNAVAILABLE", "请确认自习室已启用，时段尚未结束");
        }
    }

    private OpenSlotView view(RoomOpenSlot open) {
        return new OpenSlotView(open.id, open.room.id, open.room.name, open.serviceDate, open.slot.id,
            open.slot.label, open.slot.startTime, open.slot.endTime, open.status,
            rules.bookable(open, BookingRules.now(clock)));
    }

    private String required(String value) {
        if (value.isBlank()) throw ApiError.invalid("文本字段不能为空白");
        return value.trim();
    }
}
