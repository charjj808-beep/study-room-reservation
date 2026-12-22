package cn.studyroom;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface Rooms extends JpaRepository<StudyRoom, Long> {
    List<StudyRoom> findAllByOrderByRoomCode();
    List<StudyRoom> findByEnabledTrueOrderByRoomCode();
    Optional<StudyRoom> findByRoomCode(String roomCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from StudyRoom r where r.id = :id")
    Optional<StudyRoom> lockById(long id);
}

interface Seats extends JpaRepository<Seat, Long> {
    List<Seat> findByRoomIdOrderByRowNoAscColumnNoAsc(long roomId);
    List<Seat> findByRoomIdAndEnabledTrueOrderByRowNoAscColumnNoAsc(long roomId);
    Optional<Seat> findByIdAndRoomId(long id, long roomId);

    @Query("select s.room.id from Seat s where s.id = :id")
    Optional<Long> findRoomId(long id);
}

interface TimeSlots extends JpaRepository<TimeSlot, Long> {
    List<TimeSlot> findAllByOrderByStartTime();
}

interface OpenSlots extends JpaRepository<RoomOpenSlot, Long> {
    @EntityGraph(attributePaths = {"room", "slot"})
    Optional<RoomOpenSlot> findDetailedById(long id);

    @EntityGraph(attributePaths = {"room", "slot"})
    List<RoomOpenSlot> findByRoomIdAndServiceDateAndStatusOrderBySlotStartTime(
        long roomId, LocalDate serviceDate, OpenStatus status);

    @EntityGraph(attributePaths = {"room", "slot"})
    @Query("""
        select o from RoomOpenSlot o
        where o.serviceDate = :date and (:roomId is null or o.room.id = :roomId)
        order by o.room.roomCode, o.slot.startTime
        """)
    List<RoomOpenSlot> findForAdmin(LocalDate date, Long roomId);

    Optional<RoomOpenSlot> findByRoomIdAndServiceDateAndSlotId(long roomId, LocalDate serviceDate, long slotId);

    @Query("select o.room.id from RoomOpenSlot o where o.id = :id")
    Optional<Long> findRoomId(long id);
}
