package com.huas.seatguard.repository;

import com.huas.seatguard.domain.ReadingArea;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReadingAreaRepository extends JpaRepository<ReadingArea, Long> {
    List<ReadingArea> findAllByOrderByFloorAsc();
}
