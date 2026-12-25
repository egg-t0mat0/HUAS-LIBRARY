package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.config.AppProperties;
import com.huas.seatguard.domain.OfflineScan;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.ReviewRequest;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.OfflineScanRepository;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.ReviewRequestRepository;
import com.huas.seatguard.repository.SeatRepository;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class ReservationService {
    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final ReviewRequestRepository reviewRepository;
    private final OfflineScanRepository offlineScanRepository;
    private final ConfigService configService;
    private final CreditService creditService;
    private final NotificationService notificationService;
    private final HotPeriodService hotPeriodService;
    private final AuditService auditService;
    private final AppProperties properties;
    private final Clock clock;

    public ReservationService(UserRepository userRepository, SeatRepository seatRepository,
                              ReservationRepository reservationRepository, ReviewRequestRepository reviewRepository,
                              OfflineScanRepository offlineScanRepository, ConfigService configService,
                              CreditService creditService, NotificationService notificationService,
                              HotPeriodService hotPeriodService, AuditService auditService,
                              AppProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.reviewRepository = reviewRepository;
        this.offlineScanRepository = offlineScanRepository;
        this.configService = configService;
        this.creditService = creditService;
        this.notificationService = notificationService;
        this.hotPeriodService = hotPeriodService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    private List<ReservationStatus> holding() {
        return new ArrayList<>(ReservationStatus.HOLDING);
    }

    private List<ReservationStatus> using() {
        return new ArrayList<>(ReservationStatus.USING);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    @Transactional
    public Dtos.ReservationView create(Long userId, Dtos.CreateReservationRequest req) {
        LocalDateTime now = now();
        // Lock the user first, then the seat, so concurrent requests cannot overbook.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
        if (user.getRole() != Role.STUDENT) {
            throw ApiException.forbidden("只允许学生账号预约座位");
        }
        validateBookingTime(req.startTime(), req.endTime(), now);
        ConfigService.RuleSnapshot rules = configService.snapshot();
        Seat seat = seatRepository.findByIdForUpdate(req.seatId())
                .orElseThrow(() -> ApiException.notFound("座位不存在"));
        if (seat.isMaintenance()) {
            throw ApiException.conflict("该座位正在维修，暂不可预约");
        }
        if (reservationRepository.existsBySeatIdAndStatusIn(seat.getId(), using())) {
            throw ApiException.conflict("该座位目前仍在使用中，请稍后或选择其他座位");
        }
        if (reservationRepository.existsOverlappingForUser(userId, holding(), req.startTime(), req.endTime())) {
            throw ApiException.conflict("您已有预约与该时段重叠（含待签到、使用中、暂时离开），首尾相接才可选");
        }
        if (reservationRepository.existsOverlappingForSeat(seat.getId(), holding(), req.startTime(), req.endTime())) {
            throw ApiException.conflict("该座位在所选时段已被预约，请换一个座位或时段");
        }
        if (user.getCreditScore() < rules.lowCreditThreshold()
                && hotPeriodService.isHot(seat, req.startTime().toLocalDate(),
                req.startTime().toLocalTime(), req.endTime().toLocalTime())) {
            throw ApiException.conflict("信用分低于 " + rules.lowCreditThreshold()
                    + " 分，当前不能预约热门时段；信用分回到门槛后可实时恢复资格");
        }
        Reservation r = new Reservation();
        r.setUser(user);
        r.setSeat(seat);
        r.setStatus(ReservationStatus.PENDING_CHECKIN);
        r.setStartTime(req.startTime());
        r.setEndTime(req.endTime());
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r.setCheckinDueAt(req.startTime().plusMinutes(rules.checkinWindowMinutes()));
        r.setCheckinWindowMinutes(rules.checkinWindowMinutes());
        r.setTempLeaveMinutes(rules.tempLeaveMinutes());
        r.setMaxTempLeaveCount(rules.maxTempLeaveCount());
        r.setNoShowDeduction(rules.noShowDeduction());
        r.setTempLeaveCount(0);
        r.setTotalLeaveSeconds(0);
        r.setStartReminderSent(false);
        r.setCreditDeducted(0);
        reservationRepository.save(r);
        notificationService.send(userId, "RESERVATION_SUCCESS", "预约成功",
                "已为您预约 " + seat.getSeatCode() + "（" + seat.getArea().getName() + "），时段 "
                        + req.startTime().toLocalTime() + "–" + req.endTime().toLocalTime()
                        + "。请在 " + r.getCheckinDueAt().toLocalTime() + " 前扫码签到。", r.getId());
        return view(r, now);
    }

    private void validateBookingTime(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (start == null || end == null) {
            throw ApiException.badRequest("请选择预约的开始和结束时间");
        }
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("结束时间必须晚于开始时间");
        }
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw ApiException.badRequest("单次预约不能跨天，且只可预约当天");
        }
        if (!start.toLocalDate().equals(LocalDate.now(clock))) {
            throw ApiException.badRequest("按已确认规则，只可预约当天");
        }
        if (start.isBefore(now)) {
            throw ApiException.badRequest("预约开始时间不能早于当前时间");
        }
        if (start.getSecond() != 0 || start.getNano() != 0 || start.getMinute() % properties.getSlotMinutes() != 0) {
            throw ApiException.badRequest("开始时间必须按 " + properties.getSlotMinutes() + " 分钟整点选择");
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes % properties.getSlotMinutes() != 0) {
            throw ApiException.badRequest("单次预约时长必须是 " + properties.getSlotMinutes() + " 分钟的整数倍");
        }
        if (minutes < properties.getMinBookingMinutes() || minutes > properties.getMaxBookingMinutes()) {
            throw ApiException.badRequest("单次预约时长必须在 " + properties.getMinBookingMinutes()
                    + " 分钟至 " + properties.getMaxBookingMinutes() + " 分钟之间");
        }
        LocalTime startTime = start.toLocalTime();
        LocalTime endTime = end.toLocalTime();
        if (startTime.isBefore(properties.getOpeningStart()) || endTime.isAfter(properties.getOpeningEnd())) {
            throw ApiException.badRequest("预约时间必须在开放时段 " + properties.getOpeningStart()
                    + "–" + properties.getOpeningEnd() + " 内，且不能跨越闭馆时间");
        }
    }

    @Transactional(readOnly = true)
    public List<Dtos.ReservationView> list(Long userId) {
        LocalDateTime now = now();
        List<Dtos.ReservationView> result = new ArrayList<>();
        for (Reservation r : reservationRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            result.add(view(r, now));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Dtos.ReservationView detail(Long userId, Long id) {
        Reservation r = reservationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("预约不存在或不属于当前用户"));
        return view(r, now());
    }

    private Reservation ownedLocked(Long userId, Long id) {
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("预约不存在"));
        if (!r.getUser().getId().equals(userId)) {
            throw ApiException.notFound("预约不存在或不属于当前用户");
        }
        return r;
    }

    @Transactional
    public Dtos.ReservationView cancel(Long userId, Long id) {
        Reservation r = ownedLocked(userId, id);
        LocalDateTime now = now();
        if (r.getStatus() != ReservationStatus.PENDING_CHECKIN) {
            throw ApiException.conflict("只有尚未签到的待签到预约可以取消；已签到请使用“结束使用”");
        }
        if (!now.isBefore(r.getStartTime())) {
            throw ApiException.conflict("预约已经开始，不能取消；未签到将按超时未签到处理");
        }
        r.setStatus(ReservationStatus.CANCELLED);
        r.setEndedAt(now);
        r.setEndReason("用户主动取消（开始前）");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        notificationService.send(userId, "SEAT_RELEASED", "预约已取消，座位已释放",
                "您已取消 " + r.getSeat().getSeatCode() + " 的预约，座位已回到可选池，不扣信用分。", r.getId());
        return view(r, now);
    }

    @Transactional
    public Dtos.ReservationView checkIn(Long userId, Long id, String rawSeatCode) {
        Reservation r = ownedLocked(userId, id);
        LocalDateTime now = now();
        String seatCode = normalizeSeatCode(rawSeatCode);
        if (!r.getSeat().getSeatCode().equalsIgnoreCase(seatCode)) {
            throw ApiException.badRequest("扫到的座位与预约座位不一致，请到预约座位扫码");
        }
        if (r.getStatus() != ReservationStatus.PENDING_CHECKIN) {
            if (r.getStatus() == ReservationStatus.IN_USE || r.getStatus() == ReservationStatus.TEMPORARY_LEAVE) {
                throw ApiException.conflict("该预约已经签到，无需重复签到");
            }
            if (r.getStatus() == ReservationStatus.NO_SHOW) {
                throw ApiException.conflict("预约已超时释放；如有离线扫码记录，可申请一次人工复核");
            }
            throw ApiException.conflict("当前预约状态不能签到");
        }
        if (now.isBefore(r.getStartTime())) {
            throw ApiException.conflict("还未到签到开始时间，请在 " + r.getStartTime().toLocalTime()
                    + " 至 " + r.getCheckinDueAt().toLocalTime() + " 之间签到");
        }
        if (now.isAfter(r.getCheckinDueAt())) {
            throw ApiException.conflict("已超过签到截止时间（含两端），预约将被自动取消并释放座位");
        }
        r.setStatus(ReservationStatus.IN_USE);
        r.setCheckinAt(now);
        r.setCheckinMethod("ONLINE");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        notificationService.send(userId, "CHECKIN_SUCCESS", "签到成功",
                "您已在 " + r.getSeat().getSeatCode() + " 签到成功，请对号入座。结束前请点击“结束使用”释放座位。", r.getId());
        return view(r, now);
    }

    @Transactional
    public Dtos.OfflineCheckinResponse offlineCheckIn(Long userId, Long id, String rawSeatCode, LocalDateTime scannedAt) {
        Reservation r = ownedLocked(userId, id);
        LocalDateTime now = now();
        String seatCode = normalizeSeatCode(rawSeatCode);
        if (!r.getSeat().getSeatCode().equalsIgnoreCase(seatCode)) {
            OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "REJECTED_SEAT", "座位与预约座位不一致");
            return new Dtos.OfflineCheckinResponse(false, scan.getMessage(), false, view(r, now));
        }
        if (scannedAt == null) {
            OfflineScan scan = saveScan(r, rawSeatCode, null, now, "REJECTED_TIME_MISSING", "缺少离线扫码时间");
            return new Dtos.OfflineCheckinResponse(false, scan.getMessage(), false, view(r, now));
        }
        if (r.getStatus() == ReservationStatus.IN_USE || r.getStatus() == ReservationStatus.TEMPORARY_LEAVE) {
            OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "DUPLICATE", "该预约已签到，无需重复补交");
            return new Dtos.OfflineCheckinResponse(true, scan.getMessage(), false, view(r, now));
        }
        if (r.getStatus() == ReservationStatus.NO_SHOW) {
            boolean hasReview = reviewRepository.findByReservationId(r.getId()).isPresent();
            String message = hasReview ? "预约已爽约，且已提交过复核申请"
                    : "预约已被记为爽约；离线扫码记录已保存，可在该预约上申请一次人工复核";
            OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "EVIDENCE_ONLY", message);
            return new Dtos.OfflineCheckinResponse(false, message, !hasReview, view(r, now));
        }
        if (r.getStatus() != ReservationStatus.PENDING_CHECKIN) {
            OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "REJECTED_STATUS", "当前预约状态不能补交离线签到");
            return new Dtos.OfflineCheckinResponse(false, scan.getMessage(), false, view(r, now));
        }
        if (scannedAt.isBefore(r.getStartTime()) || scannedAt.isAfter(r.getCheckinDueAt())) {
            String message = "离线扫码时间不在有效签到窗口 " + r.getStartTime().toLocalTime()
                    + " 至 " + r.getCheckinDueAt().toLocalTime() + " 内（含两端），不能补交";
            OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "REJECTED_WINDOW", message);
            return new Dtos.OfflineCheckinResponse(false, message, false, view(r, now));
        }
        r.setStatus(ReservationStatus.IN_USE);
        r.setCheckinAt(scannedAt);
        r.setCheckinMethod("OFFLINE_CACHED");
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        OfflineScan scan = saveScan(r, rawSeatCode, scannedAt, now, "ACCEPTED", "离线扫码已补交成功");
        notificationService.send(userId, "CHECKIN_SUCCESS", "离线签到补交成功",
                "您离线扫描 " + r.getSeat().getSeatCode() + " 的记录已补交成功（扫码时间 "
                        + scannedAt.toLocalTime() + "）。", r.getId());
        return new Dtos.OfflineCheckinResponse(true, scan.getMessage(), false, view(r, now));
    }

    private OfflineScan saveScan(Reservation r, String seatCode, LocalDateTime scannedAt,
                                 LocalDateTime receivedAt, String result, String message) {
        OfflineScan scan = new OfflineScan();
        scan.setReservationId(r.getId());
        scan.setUserId(r.getUser().getId());
        scan.setSeatCode(seatCode);
        scan.setScannedAt(scannedAt);
        scan.setReceivedAt(receivedAt);
        scan.setResult(result);
        scan.setMessage(message);
        offlineScanRepository.save(scan);
        return scan;
    }

    @Transactional
    public Dtos.ReservationView temporaryLeave(Long userId, Long id) {
        Reservation r = ownedLocked(userId, id);
        if (r.getStatus() != ReservationStatus.IN_USE) {
            throw ApiException.conflict("只有使用中的预约可以暂时离开");
        }
        if (r.getTempLeaveCount() >= r.getMaxTempLeaveCount()) {
            throw ApiException.conflict("本次预约最多可暂离 " + r.getMaxTempLeaveCount() + " 次，次数已用完");
        }
        LocalDateTime now = now();
        r.setStatus(ReservationStatus.TEMPORARY_LEAVE);
        r.setLeaveAt(now);
        r.setLeaveDeadline(now.plusMinutes(r.getTempLeaveMinutes()));
        r.setTempLeaveCount(r.getTempLeaveCount() + 1);
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        return view(r, now);
    }

    @Transactional
    public Dtos.ReservationView returnFromLeave(Long userId, Long id) {
        Reservation r = ownedLocked(userId, id);
        if (r.getStatus() != ReservationStatus.TEMPORARY_LEAVE) {
            throw ApiException.conflict("当前预约不在暂时离开状态");
        }
        LocalDateTime now = now();
        if (now.isAfter(r.getLeaveDeadline())) {
            throw ApiException.conflict("已超过暂离保留时间，座位将被自动释放，不能一键恢复");
        }
        r.setTotalLeaveSeconds(r.getTotalLeaveSeconds() + nonNegativeSeconds(r.getLeaveAt(), now));
        r.setStatus(ReservationStatus.IN_USE);
        r.setLeaveAt(null);
        r.setLeaveDeadline(null);
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        return view(r, now);
    }

    @Transactional
    public Dtos.ReservationView endUse(Long userId, Long id) {
        Reservation r = ownedLocked(userId, id);
        if (!r.getStatus().isUsing()) {
            throw ApiException.conflict("当前预约不在使用中或暂时离开状态，不能结束使用");
        }
        LocalDateTime now = now();
        if (r.getStatus() == ReservationStatus.TEMPORARY_LEAVE && r.getLeaveAt() != null) {
            r.setTotalLeaveSeconds(r.getTotalLeaveSeconds() + nonNegativeSeconds(r.getLeaveAt(), now));
        }
        r.setStatus(ReservationStatus.COMPLETED);
        r.setEndedAt(now);
        r.setEndReason("用户主动结束使用");
        r.setLeaveAt(null);
        r.setLeaveDeadline(null);
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        return view(r, now);
    }

    @Transactional
    public Dtos.ReservationView adminForceRelease(AuthPrincipal admin, Long id, String reason, boolean confirmed) {
        if (!confirmed) {
            throw ApiException.badRequest("强制释放必须经过二次确认");
        }
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.codePointCount(0, cleanReason.length()) < 10) {
            throw ApiException.badRequest("强制释放原因至少需要 10 个字");
        }
        Reservation r = reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("预约不存在"));
        if (!r.getStatus().isUsing()) {
            throw ApiException.conflict("只能强制释放当前“使用中”或“暂时离开”的预约");
        }
        ReservationStatus before = r.getStatus();
        LocalDateTime now = now();
        if (before == ReservationStatus.TEMPORARY_LEAVE && r.getLeaveAt() != null) {
            r.setTotalLeaveSeconds(r.getTotalLeaveSeconds() + nonNegativeSeconds(r.getLeaveAt(), now));
        }
        r.setStatus(ReservationStatus.ADMIN_RELEASED);
        r.setEndedAt(now);
        r.setEndReason("管理员强制释放：" + cleanReason);
        r.setLeaveAt(null);
        r.setLeaveDeadline(null);
        r.setUpdatedAt(now);
        reservationRepository.save(r);
        auditService.log(admin, "FORCE_RELEASE", r.getSeat().getId(), r.getSeat().getSeatCode(),
                r.getId(), cleanReason, "释放前状态：" + before.name());
        notificationService.send(r.getUser().getId(), "SEAT_RELEASED", "座位被管理员释放",
                "管理员因以下原因强制释放了您在 " + r.getSeat().getSeatCode() + " 的座位：" + cleanReason
                        + "。本次不扣信用分。", r.getId());
        return view(r, now);
    }

    @Transactional
    public int releaseOverdueNoShows() {
        LocalDateTime now = now();
        int count = 0;
        for (Reservation listed : reservationRepository.findOverdueForCheckin(ReservationStatus.PENDING_CHECKIN, now)) {
            Reservation r = reservationRepository.findByIdForUpdate(listed.getId()).orElse(null);
            if (r == null || r.getStatus() != ReservationStatus.PENDING_CHECKIN
                    || !now.isAfter(r.getCheckinDueAt())) {
                continue;
            }
            r.setStatus(ReservationStatus.NO_SHOW);
            r.setEndedAt(now);
            r.setEndReason("预约开始后超时未签到，系统自动取消并释放");
            r.setUpdatedAt(now);
            int actual = creditService.adjust(r.getUser(), -r.getNoShowDeduction(),
                    "预约超时未签到（爽约），座位自动释放", r, now);
            r.setCreditDeducted(Math.abs(actual));
            reservationRepository.save(r);
            notificationService.send(r.getUser().getId(), "NO_SHOW_RELEASE", "预约超时未签到，座位已释放",
                    "您在 " + r.getSeat().getSeatCode() + " 的预约开始后 "
                            + r.getCheckinWindowMinutes() + " 分钟内未签到，已自动取消并释放座位。", r.getId());
            count++;
        }
        return count;
    }

    @Transactional
    public int releaseOverdueTempLeaves() {
        LocalDateTime now = now();
        int count = 0;
        for (Reservation listed : reservationRepository.findOverdueForLeave(ReservationStatus.TEMPORARY_LEAVE, now)) {
            Reservation r = reservationRepository.findByIdForUpdate(listed.getId()).orElse(null);
            if (r == null || r.getStatus() != ReservationStatus.TEMPORARY_LEAVE
                    || r.getLeaveDeadline() == null || !now.isAfter(r.getLeaveDeadline())) {
                continue;
            }
            if (r.getLeaveAt() != null) {
                r.setTotalLeaveSeconds(r.getTotalLeaveSeconds() + nonNegativeSeconds(r.getLeaveAt(), now));
            }
            r.setStatus(ReservationStatus.TEMP_LEAVE_TIMEOUT);
            r.setEndedAt(now);
            r.setEndReason("暂时离开超过 " + r.getTempLeaveMinutes() + " 分钟未返回，系统自动释放座位（不扣分）");
            r.setLeaveAt(null);
            r.setLeaveDeadline(null);
            r.setUpdatedAt(now);
            reservationRepository.save(r);
            notificationService.send(r.getUser().getId(), "SEAT_RELEASED", "暂离超时，座位已释放",
                    "您在 " + r.getSeat().getSeatCode() + " 暂时离开超过 " + r.getTempLeaveMinutes()
                            + " 分钟未返回，座位已自动释放，不扣信用分。", r.getId());
            count++;
        }
        return count;
    }

    @Transactional
    public int sendStartReminders() {
        LocalDateTime now = now();
        int count = 0;
        for (Reservation r : reservationRepository.findByStatusAndStartReminderSentFalse(ReservationStatus.PENDING_CHECKIN)) {
            if (!now.isBefore(r.getStartTime())) {
                continue;
            }
            if (!now.plusMinutes(properties.getReminderMinutes()).isBefore(r.getStartTime())) {
                notificationService.send(r.getUser().getId(), "START_REMINDER", "预约即将开始",
                        r.getSeat().getSeatCode() + "（" + r.getSeat().getArea().getName() + "）的预约将于 "
                                + r.getStartTime().toLocalTime() + " 开始，请在开始后 "
                                + r.getCheckinWindowMinutes() + " 分钟内扫码签到。", r.getId());
                r.setStartReminderSent(true);
                r.setUpdatedAt(now);
                reservationRepository.save(r);
                count++;
            }
        }
        return count;
    }

    private long nonNegativeSeconds(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null) {
            return 0;
        }
        return Math.max(0, Duration.between(from, to).getSeconds());
    }

    private String normalizeSeatCode(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.regionMatches(true, 0, "SEAT:", 0, 5)) {
            s = s.substring(5);
        }
        return s.toUpperCase(Locale.ROOT).trim();
    }

    public Dtos.ReservationView view(Reservation r, LocalDateTime now) {
        ReviewRequest review = reviewRepository.findByReservationId(r.getId()).orElse(null);
        List<OfflineScan> scans = offlineScanRepository.findByReservationIdOrderByReceivedAtDesc(r.getId());
        return Views.reservation(r, now, review, scans);
    }
}
