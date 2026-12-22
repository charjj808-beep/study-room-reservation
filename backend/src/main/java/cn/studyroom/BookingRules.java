package cn.studyroom;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("studyroom.rules")
record BookingRules(int bookAheadDays, int bookingCutoffMinutes, int checkInEarlyMinutes,
                    int checkInGraceMinutes, int lateBookingGraceMinutes) {
    static LocalDateTime now(Clock clock) {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    boolean dateAllowed(LocalDate date, LocalDate today) {
        return !date.isBefore(today) && !date.isAfter(today.plusDays(bookAheadDays));
    }

    boolean bookable(RoomOpenSlot slot, LocalDateTime now) {
        return slot.status == OpenStatus.OPEN && slot.room.enabled
            && dateAllowed(slot.serviceDate, now.toLocalDate())
            && now.isBefore(slot.endsAt().minusMinutes(bookingCutoffMinutes));
    }

    LocalDateTime checkInDeadline(LocalDateTime startsAt, LocalDateTime createdAt) {
        LocalDateTime deadline = startsAt.plusMinutes(checkInGraceMinutes);
        LocalDateTime lateDeadline = createdAt.plusMinutes(lateBookingGraceMinutes);
        return !createdAt.isBefore(startsAt) && lateDeadline.isAfter(deadline) ? lateDeadline : deadline;
    }
}
