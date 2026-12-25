package com.huas.seatguard.service;

import com.huas.seatguard.domain.OfflineScan;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.ReviewRequest;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;

import java.time.LocalDateTime;
import java.util.List;

public final class Views {
    private Views() {}

    public static Dtos.ReservationView reservation(Reservation r, LocalDateTime now,
                                                    ReviewRequest latestReview, List<OfflineScan> scans) {
        ReservationStatus s = r.getStatus();
        boolean canCancel = s == ReservationStatus.PENDING_CHECKIN && now.isBefore(r.getStartTime());
        boolean canCheckin = s == ReservationStatus.PENDING_CHECKIN
                && !now.isBefore(r.getStartTime()) && !now.isAfter(r.getCheckinDueAt());
        boolean canTempLeave = s == ReservationStatus.IN_USE && r.getTempLeaveCount() < r.getMaxTempLeaveCount();
        boolean canReturn = s == ReservationStatus.TEMPORARY_LEAVE && r.getLeaveDeadline() != null
                && !now.isAfter(r.getLeaveDeadline());
        boolean canEnd = s == ReservationStatus.IN_USE || s == ReservationStatus.TEMPORARY_LEAVE;
        List<OfflineScan> scanList = scans == null ? List.of() : scans;
        Dtos.ReviewView review = latestReview == null ? null
                : review(latestReview, r.getUser(), scanList);
        List<Dtos.OfflineScanView> scanViews = scanList.stream().map(o -> new Dtos.OfflineScanView(
                o.getId(), o.getSeatCode(), o.getScannedAt(), o.getReceivedAt(), o.getResult(), o.getMessage())
        ).toList();
        return new Dtos.ReservationView(r.getId(), r.getSeat().getId(), r.getSeat().getSeatCode(),
                r.getSeat().getArea().getName(), r.getSeat().getArea().getFloor(), r.getSeat().getSeatType(),
                r.getStartTime(), r.getEndTime(), s.name(), r.getCreatedAt(), r.getCheckinDueAt(),
                r.getCheckinAt(), r.getCheckinMethod(), r.getCheckinWindowMinutes(),
                r.getTempLeaveCount(), r.getMaxTempLeaveCount(), r.getTempLeaveMinutes(),
                r.getLeaveDeadline(), r.getEndedAt(), r.getEndReason(), r.getCreditDeducted(),
                r.isStartReminderSent(), canCancel, canCheckin, canTempLeave, canReturn, canEnd, review, scanViews);
    }

    public static Dtos.ReviewView review(ReviewRequest r, User applicant, List<OfflineScan> scans) {
        List<Dtos.OfflineScanView> scanViews = scans.stream().map(o -> new Dtos.OfflineScanView(
                o.getId(), o.getSeatCode(), o.getScannedAt(), o.getReceivedAt(), o.getResult(), o.getMessage())
        ).toList();
        String applicantName = applicant == null ? null : applicant.getName();
        String applicantUsername = applicant == null ? null : applicant.getUsername();
        return new Dtos.ReviewView(r.getId(), r.getReservation().getId(), r.getReservation().getStatus().name(),
                r.getReservation().getSeat().getSeatCode(), r.getApplicantUserId(), applicantName,
                applicantUsername, r.getReason(), r.getScanTime(), r.getCreatedAt(), r.getStatus(),
                r.getResolvedAt(), r.getAdminNote(), scanViews);
    }
}
