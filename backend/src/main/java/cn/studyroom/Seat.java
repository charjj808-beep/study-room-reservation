package cn.studyroom;

import jakarta.persistence.*;

@Entity
class Seat {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    StudyRoom room;
    String seatCode;
    int rowNo;
    int columnNo;
    boolean enabled = true;

    protected Seat() {}

    Seat(StudyRoom room, String seatCode, int rowNo, int columnNo) {
        this.room = room;
        this.seatCode = seatCode;
        this.rowNo = rowNo;
        this.columnNo = columnNo;
    }
}
