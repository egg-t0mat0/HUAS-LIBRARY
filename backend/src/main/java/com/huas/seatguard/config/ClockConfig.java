package com.huas.seatguard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {
    @Bean
    public Clock clock(AppProperties properties) {
        return Clock.system(properties.zone());
    }
}
