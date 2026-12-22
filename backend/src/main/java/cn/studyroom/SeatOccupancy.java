package cn.studyroom;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
class SeatOccupancy {
    @Id
    @Column(name = "reservation_id")
    Long reservationId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    Seat seat;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    RoomOpenSlot openSlot;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    Account student;
    LocalDate serviceDate;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    TimeSlot slot;

    protected SeatOccupancy() {}

    SeatOccupancy(Reservation reservation) {
        reservationId = reservation.id;
        seat = reservation.seat;
        openSlot = reservation.openSlot;
        student = reservation.student;
        serviceDate = reservation.openSlot.serviceDate;
        slot = reservation.openSlot.slot;
    }
}
