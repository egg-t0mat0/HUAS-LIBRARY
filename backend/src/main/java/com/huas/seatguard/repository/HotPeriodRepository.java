package com.huas.seatguard.repository;

import com.huas.seatguard.domain.HotPeriod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotPeriodRepository extends JpaRepository<HotPeriod, Long> {
    List<HotPeriod> findAllByOrderByIdAsc();
}
