package cn.studyroom;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface Reservations extends JpaRepository<Reservation, Long> {
    String ADMIN_FILTER = """
        (:roomId is null or r.openSlot.room.id = :roomId)
        and r.openSlot.serviceDate between :fromDate and :toDate
        """;

    @EntityGraph(attributePaths = {"student", "seat", "openSlot.room", "openSlot.slot"})
    Optional<Reservation> findDetailedById(long id);

    @EntityGraph(attributePaths = {"student", "seat", "openSlot.room", "openSlot.slot"})
    @Query("""
        select r from Reservation r where r.student.id = :studentId
        and (:status is null or r.status = :status)
        """)
    Page<Reservation> findForStudent(long studentId, ReservationStatus status, Pageable page);

    @EntityGraph(attributePaths = {"student", "seat", "openSlot.room", "openSlot.slot"})
    @Query("select r from Reservation r where " + ADMIN_FILTER + " and (:status is null or r.status = :status)")
    Page<Reservation> findForAdmin(Long roomId, LocalDate fromDate, LocalDate toDate,
                                   ReservationStatus status, Pageable page);

    interface StatusCount {
        ReservationStatus getStatus();
        long getTotal();
    }

    @Query("select r.status as status, count(r) as total from Reservation r where " + ADMIN_FILTER + " group by r.status")
    List<StatusCount> countByStatus(Long roomId, LocalDate fromDate, LocalDate toDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id and r.student.id = :studentId")
    Optional<Reservation> lockOwned(long id, long studentId);

    @Modifying(clearAutomatically = true)
    @Query("""
        update Reservation r set r.status = CHECKED_IN, r.checkedInAt = :now
        where r.id = :id and r.status = PENDING and r.checkInOpensAt <= :now and r.checkInDeadline > :now
        """)
    int checkIn(long id, LocalDateTime now);

    @Modifying(clearAutomatically = true)
    @Query("""
        update Reservation r set r.status = CANCELLED, r.cancelledAt = :now
        where r.id = :id and r.status = PENDING and r.checkInDeadline > :now
        """)
    int cancel(long id, LocalDateTime now);

    @Modifying
    @Query("""
        update Reservation r set r.status = EXPIRED, r.expiredAt = :now
        where r.id = :id and r.status = PENDING and r.checkInDeadline <= :now
        """)
    int expire(long id, LocalDateTime now);

    @Modifying
    @Query("""
        update Reservation r set r.status = COMPLETED, r.completedAt = :now
        where r.id = :id and r.status = CHECKED_IN and r.endsAt <= :now
        """)
    int complete(long id, LocalDateTime now);

    @Query("""
        select r.id from Reservation r where
        (r.status = PENDING and r.checkInDeadline <= :now) or
        (r.status = CHECKED_IN and r.endsAt <= :now)
        order by r.id
        """)
    List<Long> findDue(LocalDateTime now, Pageable batch);

    @Query("""
        select count(r) from Reservation r where r.openSlot.room.id = :roomId
        and (:seatId is null or r.seat.id = :seatId)
        and (:openSlotId is null or r.openSlot.id = :openSlotId)
        and ((r.status = PENDING and r.checkInDeadline > :now)
             or (r.status = CHECKED_IN and r.endsAt > :now))
        """)
    long countActive(long roomId, Long seatId, Long openSlotId, LocalDateTime now);
}

interface Occupancies extends JpaRepository<SeatOccupancy, Long> {
    @Query("select o.seat.id from SeatOccupancy o where o.openSlot.id = :openSlotId")
    Set<Long> occupiedSeatIds(long openSlotId);

    @Modifying
    @Query("delete from SeatOccupancy o where o.reservationId = :reservationId")
    int release(long reservationId);
}
