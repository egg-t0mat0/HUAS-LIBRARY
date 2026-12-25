package com.huas.seatguard.repository;

import com.huas.seatguard.domain.AppealStatus;
import com.huas.seatguard.domain.CreditAppeal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CreditAppealRepository extends JpaRepository<CreditAppeal, Long> {
    List<CreditAppeal> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<CreditAppeal> findByStatusOrderByCreatedAtAsc(AppealStatus status);
    List<CreditAppeal> findAllByOrderByCreatedAtDesc();
    Optional<CreditAppeal> findByCreditRecordId(Long creditRecordId);
    boolean existsByCreditRecordId(Long creditRecordId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CreditAppeal a join fetch a.creditRecord where a.id = :id")
    Optional<CreditAppeal> findByIdForUpdate(@Param("id") Long id);
}
