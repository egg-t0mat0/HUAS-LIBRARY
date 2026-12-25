package com.huas.seatguard.repository;

import com.huas.seatguard.domain.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    Optional<Seat> findBySeatCode(String seatCode);
    List<Seat> findAllByOrderByAreaFloorAscSeatCodeAsc();
    long countByMaintenanceFalse();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Seat s join fetch s.area where s.id = :id")
    Optional<Seat> findByIdForUpdate(@Param("id") Long id);
}
