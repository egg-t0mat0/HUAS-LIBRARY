package com.huas.seatguard.repository;

import com.huas.seatguard.domain.ConfigItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfigItemRepository extends JpaRepository<ConfigItem, String> {
}
