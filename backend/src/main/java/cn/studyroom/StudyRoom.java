package cn.studyroom;

import jakarta.persistence.*;

@Entity
@Table(name = "study_room")
class StudyRoom {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String roomCode;
    String name;
    String location;
    boolean enabled = true;

    protected StudyRoom() {}

    StudyRoom(String roomCode, String name, String location) {
        this.roomCode = roomCode;
        this.name = name;
        this.location = location;
    }
}
