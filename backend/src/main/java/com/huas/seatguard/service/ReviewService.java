package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.OfflineScan;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.ReviewRequest;
import com.huas.seatguard.domain.ReviewStatus;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.OfflineScanRepository;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.ReviewRequestRepository;
import com.huas.seatguard.repository.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReviewService {
    private final ReviewRequestRepository reviewRepository;
    private final ReservationRepository reservationRepository;
    private final OfflineScanRepository offlineScanRepository;
    private final SeatRepository seatRepository;
    private final CreditService creditService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final Clock clock;

    public ReviewService(ReviewRequestRepository reviewRepository, ReservationRepository reservationRepository,
                         OfflineScanRepository offlineScanRepository, SeatRepository seatRepository,
                         CreditService creditService, NotificationService notificationService,
                         AuditService auditService, Clock clock) {
        this.reviewRepository = reviewRepository;
        this.reservationRepository = reservationRepository;
        this.offlineScanRepository = offlineScanRepository;
        this.seatRepository = seatRepository;
        this.creditService = creditService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public Dtos.ReviewView apply(Long userId, Long reservationId, String reason, LocalDateTime suppliedScanTime) {
        Reservation r = reservationRepository.findByIdForUpdate(reservationId)
                .orElseThrow(() -> ApiException.notFound("预约不存在"));
        if (!r.getUser().getId().equals(userId)) {
            throw ApiException.notFound("预约不存在或不属于当前用户");
        }
        if (r.getStatus() != ReservationStatus.NO_SHOW) {
            throw ApiException.conflict("只有已被记为爽约的预约可以申请人工复核");
        }
        if (reviewRepository.findByReservationId(reservationId).isPresent()) {
            throw ApiException.conflict("该预约已经使用过唯一一次人工复核机会");
        }
        LocalDateTime scanTime = suppliedScanTime;
        if (scanTime == null) {
            List<OfflineScan> scans = offlineScanRepository.findByReservationIdOrderByReceivedAtDesc(reservationId);
            scanTime = scans.stream().filter(s -> s.getScannedAt() != null).map(OfflineScan::getScannedAt)
                    .findFirst().orElse(null);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        ReviewRequest req = new ReviewRequest();
        req.setReservation(r);
        req.setApplicantUserId(userId);
        req.setReason(reason.trim());
        req.setScanTime(scanTime);
        req.setStatus(ReviewStatus.PENDING);
        req.setCreatedAt(now);
        reviewRepository.save(req);
        return view(req, r.getUser());
    }

    @Transactional(readOnly = true)
    public List<Dtos.ReviewView> listForAdmin(String status) {
        List<ReviewRequest> rows;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            rows = reviewRepository.findAllByOrderByCreatedAtDesc();
        } else {
            ReviewStatus st;
            try {
                st = ReviewStatus.valueOf(status.toUpperCase());
            } catch (Exception e) {
                throw ApiException.badRequest("未知的复核状态：" + status);
            }
            rows = new ArrayList<>(reviewRepository.findByStatusOrderByCreatedAtAsc(st));
        }
        return rows.stream().map(r -> view(r, r.getReservation().getUser())).toList();
    }

    @Transactional
    public Dtos.ReviewView resolve(AuthPrincipal admin, Long reviewId, boolean approve, String note) {
        ReviewRequest review = reviewRepository.findByIdForUpdate(reviewId)
                .orElseThrow(() -> ApiException.notFound("复核申请不存在"));
        if (review.getStatus() != ReviewStatus.PENDING) {
            throw ApiException.conflict("该复核申请已经处理过，不能重复审核");
        }
        Reservation r = review.getReservation();
        LocalDateTime now = LocalDateTime.now(clock);
        String cleanNote = note == null ? null : note.trim();
        if (cleanNote != null && cleanNote.isEmpty()) {
            cleanNote = null;
        }
        review.setResolvedAt(now);
        review.setResolvedBy(admin.userId());
        review.setAdminNote(cleanNote);
        if (approve) {
            // Lock the seat to avoid racing a new booking while deciding whether the old seat can be restored.
            seatRepository.findByIdForUpdate(r.getSeat().getId());
            boolean seatFree = reservationRepository
                    .findBySeatIdAndStatusInOrderByCreatedAtDesc(r.getSeat().getId(),
                            new ArrayList<>(ReservationStatus.HOLDING))
                    .stream().noneMatch(other -> !other.getId().equals(r.getId()));
            int restore = r.getCreditDeducted();
            if (restore > 0) {
                creditService.adjust(r.getUser(), restore, "离线签到复核通过，恢复爽约扣分", r, now);
                r.setCreditDeducted(0);
            }
            if (seatFree) {
                r.setStatus(ReservationStatus.IN_USE);
                r.setCheckinAt(review.getScanTime() == null ? now : review.getScanTime());
                r.setCheckinMethod("MANUAL_REVIEW");
                r.setEndedAt(null);
                r.setEndReason(null);
                r.setLeaveAt(null);
                r.setLeaveDeadline(null);
                r.setUpdatedAt(now);
                reservationRepository.save(r);
                notificationService.send(r.getUser().getId(), "REVIEW_APPROVED", "人工复核通过，已恢复预约",
                        "管理员已通过您对 " + r.getSeat().getSeatCode() + " 的离线扫码复核，预约已恢复为已签到"
                                + (restore > 0 ? "，并恢复 " + restore + " 分信用分。" : "。"), r.getId());
            } else {
                r.setUpdatedAt(now);
                reservationRepository.save(r);
                String suffix = "原座位已被占用，本次只恢复信用分，不占回原座位。";
                if (cleanNote == null) {
                    review.setAdminNote(suffix);
                } else if (!cleanNote.contains(suffix)) {
                    review.setAdminNote(cleanNote + " " + suffix);
                }
                notificationService.send(r.getUser().getId(), "REVIEW_APPROVED_CREDIT_ONLY",
                        "人工复核通过，已恢复信用分",
                        "管理员已通过您对 " + r.getSeat().getSeatCode() + " 的离线扫码复核。"
                                + suffix + (restore > 0 ? "已恢复 " + restore + " 分。" : ""), r.getId());
            }
            review.setStatus(ReviewStatus.APPROVED);
            auditService.log(admin, "REVIEW_APPROVE", r.getSeat().getId(), r.getSeat().getSeatCode(),
                    r.getId(), "离线签到复核通过", (seatFree ? "恢复原座位与信用分" : "座位已占用，仅恢复信用分"));
        } else {
            review.setStatus(ReviewStatus.REJECTED);
            notificationService.send(r.getUser().getId(), "REVIEW_REJECTED", "人工复核未通过",
                    "很遗憾，您对 " + r.getSeat().getSeatCode() + " 的离线扫码复核未通过"
                            + (cleanNote == null ? "。" : "：" + cleanNote + "。"), r.getId());
            auditService.log(admin, "REVIEW_REJECT", r.getSeat().getId(), r.getSeat().getSeatCode(),
                    r.getId(), "离线签到复核驳回", cleanNote);
        }
        reviewRepository.save(review);
        return view(review, r.getUser());
    }

    private Dtos.ReviewView view(ReviewRequest review, com.huas.seatguard.domain.User applicant) {
        List<OfflineScan> scans = offlineScanRepository
                .findByReservationIdOrderByReceivedAtDesc(review.getReservation().getId());
        return Views.review(review, applicant, scans);
    }
}
