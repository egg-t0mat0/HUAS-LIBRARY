package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.domain.CreditRecord;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.CreditRecordRepository;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

@Service
public class CreditService {
    private final UserRepository userRepository;
    private final CreditRecordRepository recordRepository;
    private final NotificationService notificationService;
    private final ConfigService configService;
    private final Clock clock;

    public CreditService(UserRepository userRepository, CreditRecordRepository recordRepository,
                         NotificationService notificationService, ConfigService configService, Clock clock) {
        this.userRepository = userRepository;
        this.recordRepository = recordRepository;
        this.notificationService = notificationService;
        this.configService = configService;
        this.clock = clock;
    }

    /**
     * Applies an already-computed credit delta. The caller must provide a managed User inside a transaction.
     * Returns the actual change after applying the 0..maxCredit bounds.
     */
    @Transactional
    public int adjust(User user, int requestedDelta, String reason, Reservation reservation, LocalDateTime now) {
        int max = configService.getInt(ConfigService.MAX_CREDIT);
        int before = user.getCreditScore();
        int after = Math.max(0, Math.min(max, before + requestedDelta));
        int actual = after - before;
        if (actual == 0) {
            return 0;
        }
        user.setCreditScore(after);
        userRepository.save(user);
        CreditRecord record = new CreditRecord();
        record.setUserId(user.getId());
        record.setReservationId(reservation == null ? null : reservation.getId());
        record.setSeatCode(reservation == null ? null : reservation.getSeat().getSeatCode());
        record.setDelta(actual);
        record.setBalanceAfter(after);
        record.setReason(reason);
        record.setCreatedAt(now);
        recordRepository.save(record);
        notificationService.send(user.getId(), "CREDIT_CHANGE", "信用分变动",
                "信用分 " + (actual > 0 ? "+" : "") + actual + "，当前 " + after + " 分。原因：" + reason,
                reservation == null ? null : reservation.getId());
        return actual;
    }

    @Transactional(readOnly = true)
    public Dtos.CreditPage page(Long userId, int page, int size) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("用户不存在"));
        int safeSize = Math.max(1, Math.min(size, 50));
        int safePage = Math.max(0, page);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime since = now.minusDays(30);
        Page<CreditRecord> result = recordRepository
                .findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(userId, since,
                        PageRequest.of(safePage, safeSize));
        List<Dtos.CreditRecordView> records = result.getContent().stream()
                .map(r -> new Dtos.CreditRecordView(r.getId(), r.getDelta(), r.getBalanceAfter(),
                        r.getReason(), r.getSeatCode(), r.getCreatedAt()))
                .toList();
        int threshold = configService.getInt(ConfigService.LOW_CREDIT_THRESHOLD);
        return new Dtos.CreditPage(user.getCreditScore(), threshold, user.getCreditScore() >= threshold,
                result.getNumber(), result.getSize(), result.getTotalPages(), result.getTotalElements(), records);
    }

    /**
     * Monthly recovery with catch-up: every missed natural month (Asia/Shanghai) is processed once.
     */
    @Transactional
    public void runMonthlyRecovery() {
        YearMonth current = YearMonth.now(clock);
        int recovery = configService.getInt(ConfigService.MONTHLY_RECOVERY);
        LocalDateTime now = LocalDateTime.now(clock);
        for (User user : userRepository.findByRole(Role.STUDENT)) {
            YearMonth cursor;
            if (user.getLastRecoveryMonth() == null || user.getLastRecoveryMonth().isBlank()) {
                cursor = current.minusMonths(1);
            } else {
                try {
                    cursor = YearMonth.parse(user.getLastRecoveryMonth());
                } catch (Exception e) {
                    cursor = current.minusMonths(1);
                }
            }
            if (cursor.isBefore(current.minusMonths(120))) {
                cursor = current.minusMonths(120);
            }
            while (cursor.isBefore(current)) {
                cursor = cursor.plusMonths(1);
                if (recovery > 0) {
                    adjust(user, recovery, cursor + " 月度信用恢复", null, now);
                }
            }
            if (!current.toString().equals(user.getLastRecoveryMonth())) {
                user.setLastRecoveryMonth(current.toString());
                userRepository.save(user);
            }
        }
    }
}
