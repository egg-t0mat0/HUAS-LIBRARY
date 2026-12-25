package com.huas.seatguard;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public class MutableClock extends Clock {
    private final ZoneId zone;
    private Instant instant;

    public MutableClock(LocalDateTime dateTime, ZoneId zone) {
        this.zone = zone;
        this.instant = dateTime.atZone(zone).toInstant();
    }

    public void set(LocalDateTime dateTime) {
        this.instant = dateTime.atZone(zone).toInstant();
    }

    public void advanceMinutes(long minutes) {
        this.instant = this.instant.plusSeconds(minutes * 60);
    }

    public void advanceSeconds(long seconds) {
        this.instant = this.instant.plusSeconds(seconds);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new MutableClock(LocalDateTime.ofInstant(instant, zone), zone);
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
