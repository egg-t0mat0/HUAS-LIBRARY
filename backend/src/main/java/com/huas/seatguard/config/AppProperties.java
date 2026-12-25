package com.huas.seatguard.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.LocalTime;
import java.time.ZoneId;

@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private String timezone = "Asia/Shanghai";
    private LocalTime openingStart = LocalTime.of(8, 0);
    private LocalTime openingEnd = LocalTime.of(22, 0);
    private int slotMinutes = 30;
    private int minBookingMinutes = 30;
    private int maxBookingMinutes = 240;
    private int reminderMinutes = 10;

    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public LocalTime getOpeningStart() { return openingStart; }
    public void setOpeningStart(LocalTime openingStart) { this.openingStart = openingStart; }
    public LocalTime getOpeningEnd() { return openingEnd; }
    public void setOpeningEnd(LocalTime openingEnd) { this.openingEnd = openingEnd; }
    public int getSlotMinutes() { return slotMinutes; }
    public void setSlotMinutes(int slotMinutes) { this.slotMinutes = slotMinutes; }
    public int getMinBookingMinutes() { return minBookingMinutes; }
    public void setMinBookingMinutes(int minBookingMinutes) { this.minBookingMinutes = minBookingMinutes; }
    public int getMaxBookingMinutes() { return maxBookingMinutes; }
    public void setMaxBookingMinutes(int maxBookingMinutes) { this.maxBookingMinutes = maxBookingMinutes; }
    public int getReminderMinutes() { return reminderMinutes; }
    public void setReminderMinutes(int reminderMinutes) { this.reminderMinutes = reminderMinutes; }
    public ZoneId zone() { return ZoneId.of(timezone); }
}
