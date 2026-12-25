package com.huas.seatguard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReservationStatus status;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @Column(nullable = false)
    private LocalDateTime checkinDueAt;

    private LocalDateTime checkinAt;

    @Column(length = 24)
    private String checkinMethod;

    @Column(nullable = false)
    private int checkinWindowMinutes;

    @Column(nullable = false)
    private int tempLeaveMinutes;

    @Column(nullable = false)
    private int maxTempLeaveCount;

    @Column(nullable = false)
    private int noShowDeduction;

    @Column(nullable = false)
    private int tempLeaveCount;

    private LocalDateTime leaveAt;
    private LocalDateTime leaveDeadline;

    @Column(nullable = false)
    private long totalLeaveSeconds;

    private LocalDateTime endedAt;

    @Column(length = 500)
    private String endReason;

    @Column(nullable = false)
    private boolean startReminderSent;

    @Column(nullable = false)
    private int creditDeducted;

    @Version
    private long version;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Seat getSeat() { return seat; }
    public void setSeat(Seat seat) { this.seat = seat; }
    public ReservationStatus getStatus() { return status; }
    public void setStatus(ReservationStatus status) { this.status = status; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public LocalDateTime getCheckinDueAt() { return checkinDueAt; }
    public void setCheckinDueAt(LocalDateTime checkinDueAt) { this.checkinDueAt = checkinDueAt; }
    public LocalDateTime getCheckinAt() { return checkinAt; }
    public void setCheckinAt(LocalDateTime checkinAt) { this.checkinAt = checkinAt; }
    public String getCheckinMethod() { return checkinMethod; }
    public void setCheckinMethod(String checkinMethod) { this.checkinMethod = checkinMethod; }
    public int getCheckinWindowMinutes() { return checkinWindowMinutes; }
    public void setCheckinWindowMinutes(int checkinWindowMinutes) { this.checkinWindowMinutes = checkinWindowMinutes; }
    public int getTempLeaveMinutes() { return tempLeaveMinutes; }
    public void setTempLeaveMinutes(int tempLeaveMinutes) { this.tempLeaveMinutes = tempLeaveMinutes; }
    public int getMaxTempLeaveCount() { return maxTempLeaveCount; }
    public void setMaxTempLeaveCount(int maxTempLeaveCount) { this.maxTempLeaveCount = maxTempLeaveCount; }
    public int getNoShowDeduction() { return noShowDeduction; }
    public void setNoShowDeduction(int noShowDeduction) { this.noShowDeduction = noShowDeduction; }
    public int getTempLeaveCount() { return tempLeaveCount; }
    public void setTempLeaveCount(int tempLeaveCount) { this.tempLeaveCount = tempLeaveCount; }
    public LocalDateTime getLeaveAt() { return leaveAt; }
    public void setLeaveAt(LocalDateTime leaveAt) { this.leaveAt = leaveAt; }
    public LocalDateTime getLeaveDeadline() { return leaveDeadline; }
    public void setLeaveDeadline(LocalDateTime leaveDeadline) { this.leaveDeadline = leaveDeadline; }
    public long getTotalLeaveSeconds() { return totalLeaveSeconds; }
    public void setTotalLeaveSeconds(long totalLeaveSeconds) { this.totalLeaveSeconds = totalLeaveSeconds; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public String getEndReason() { return endReason; }
    public void setEndReason(String endReason) { this.endReason = endReason; }
    public boolean isStartReminderSent() { return startReminderSent; }
    public void setStartReminderSent(boolean startReminderSent) { this.startReminderSent = startReminderSent; }
    public int getCreditDeducted() { return creditDeducted; }
    public void setCreditDeducted(int creditDeducted) { this.creditDeducted = creditDeducted; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
