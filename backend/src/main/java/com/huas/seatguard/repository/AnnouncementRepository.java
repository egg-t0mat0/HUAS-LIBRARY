package com.huas.seatguard.repository;

import com.huas.seatguard.domain.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {
    List<Announcement> findAllByOrderByCreatedAtDesc();
    List<Announcement> findByPublishedTrueOrderByCreatedAtDesc();
}
