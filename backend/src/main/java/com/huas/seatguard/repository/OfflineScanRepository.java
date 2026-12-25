package com.huas.seatguard.repository;

import com.huas.seatguard.domain.OfflineScan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OfflineScanRepository extends JpaRepository<OfflineScan, Long> {
    List<OfflineScan> findByReservationIdOrderByReceivedAtDesc(Long reservationId);
}
