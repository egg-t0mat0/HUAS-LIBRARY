package com.huas.seatguard.repository;

import com.huas.seatguard.domain.CreditRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface CreditRecordRepository extends JpaRepository<CreditRecord, Long> {
    Page<CreditRecord> findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long userId, LocalDateTime since, Pageable pageable);

    List<CreditRecord> findByUserIdOrderByCreatedAtDesc(Long userId);
}
