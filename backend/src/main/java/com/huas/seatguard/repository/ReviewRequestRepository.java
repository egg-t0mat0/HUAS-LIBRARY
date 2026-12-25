package com.huas.seatguard.repository;

import com.huas.seatguard.domain.ReviewRequest;
import com.huas.seatguard.domain.ReviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRequestRepository extends JpaRepository<ReviewRequest, Long> {
    Optional<ReviewRequest> findByReservationId(Long reservationId);
    List<ReviewRequest> findByApplicantUserIdOrderByCreatedAtDesc(Long applicantUserId);
    List<ReviewRequest> findByStatusOrderByCreatedAtAsc(ReviewStatus status);
    List<ReviewRequest> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReviewRequest r join fetch r.reservation res join fetch res.user join fetch res.seat s join fetch s.area where r.id = :id")
    Optional<ReviewRequest> findByIdForUpdate(@Param("id") Long id);
}
