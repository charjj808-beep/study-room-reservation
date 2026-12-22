package cn.studyroom;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

enum OpenStatus { OPEN, CLOSED }

@Entity
class RoomOpenSlot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    StudyRoom room;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    TimeSlot slot;
    LocalDate serviceDate;
    @Enumerated(EnumType.STRING)
    OpenStatus status = OpenStatus.OPEN;

    protected RoomOpenSlot() {}

    RoomOpenSlot(StudyRoom room, LocalDate serviceDate, TimeSlot slot) {
        this.room = room;
        this.serviceDate = serviceDate;
        this.slot = slot;
    }

    LocalDateTime startsAt() {
        return serviceDate.atTime(slot.startTime);
    }

    LocalDateTime endsAt() {
        return serviceDate.atTime(slot.endTime);
    }
}
