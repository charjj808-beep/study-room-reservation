package cn.studyroom;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
class Reservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    Account student;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    Seat seat;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    RoomOpenSlot openSlot;
    @Enumerated(EnumType.STRING)
    ReservationStatus status = ReservationStatus.PENDING;
    LocalDateTime createdAt;
    LocalDateTime checkInOpensAt;
    LocalDateTime checkInDeadline;
    LocalDateTime endsAt;
    LocalDateTime checkedInAt;
    LocalDateTime cancelledAt;
    LocalDateTime expiredAt;
    LocalDateTime completedAt;

    protected Reservation() {}

    Reservation(Account student, Seat seat, RoomOpenSlot openSlot, LocalDateTime now, BookingRules rules) {
        this.student = student;
        this.seat = seat;
        this.openSlot = openSlot;
        createdAt = now;
        checkInOpensAt = openSlot.startsAt().minusMinutes(rules.checkInEarlyMinutes());
        checkInDeadline = rules.checkInDeadline(openSlot.startsAt(), now);
        endsAt = openSlot.endsAt();
    }
}
