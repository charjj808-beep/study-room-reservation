package cn.studyroom;

import jakarta.persistence.*;
import java.time.LocalTime;

@Entity
class TimeSlot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String label;
    LocalTime startTime;
    LocalTime endTime;
}
