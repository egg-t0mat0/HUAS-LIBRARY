package com.huas.seatguard.repository;

import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Reservation> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r join fetch r.seat s join fetch s.area join fetch r.user where r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select count(r) > 0 from Reservation r
        where r.user.id = :userId and r.status in :statuses
          and r.startTime < :endTime and r.endTime > :startTime
        """)
    boolean existsOverlappingForUser(@Param("userId") Long userId,
                                     @Param("statuses") List<ReservationStatus> statuses,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);

    @Query("""
        select count(r) > 0 from Reservation r
        where r.seat.id = :seatId and r.status in :statuses
          and r.startTime < :endTime and r.endTime > :startTime
        """)
    boolean existsOverlappingForSeat(@Param("seatId") Long seatId,
                                     @Param("statuses") List<ReservationStatus> statuses,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);

    boolean existsBySeatIdAndStatusIn(Long seatId, List<ReservationStatus> statuses);

    List<Reservation> findBySeatIdAndStatusInOrderByCreatedAtDesc(Long seatId, List<ReservationStatus> statuses);

    List<Reservation> findByStatusInOrderByCreatedAtDesc(List<ReservationStatus> statuses);

    @Query("""
        select r from Reservation r
        where r.status = :status and r.checkinDueAt < :now
        order by r.checkinDueAt asc
        """)
    List<Reservation> findOverdueForCheckin(@Param("status") ReservationStatus status,
                                            @Param("now") LocalDateTime now);

    @Query("""
        select r from Reservation r
        where r.status = :status and r.leaveDeadline < :now
        order by r.leaveDeadline asc
        """)
    List<Reservation> findOverdueForLeave(@Param("status") ReservationStatus status,
                                          @Param("now") LocalDateTime now);

    List<Reservation> findByStatusAndStartReminderSentFalse(ReservationStatus status);
}
