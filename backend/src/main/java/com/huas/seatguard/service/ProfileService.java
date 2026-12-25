package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.domain.AppealStatus;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.CreditAppealRepository;
import com.huas.seatguard.repository.NotificationRepository;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;

@Service
public class ProfileService {
    private static final EnumSet<ReservationStatus> ACTIVE = EnumSet.of(
            ReservationStatus.PENDING_CHECKIN, ReservationStatus.IN_USE, ReservationStatus.TEMPORARY_LEAVE);
    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final NotificationRepository notificationRepository;
    private final CreditAppealRepository appealRepository;
    private final ConfigService configService;
    private final Clock clock;

    public ProfileService(UserRepository userRepository, ReservationRepository reservationRepository,
                          NotificationRepository notificationRepository, CreditAppealRepository appealRepository,
                          ConfigService configService, Clock clock) {
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.notificationRepository = notificationRepository;
        this.appealRepository = appealRepository;
        this.configService = configService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dtos.ProfileView profile(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("用户不存在"));
        List<Reservation> rows = reservationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        long active = 0, completed = 0, noShows = 0, usageSeconds = 0;
        for (Reservation r : rows) {
            if (ACTIVE.contains(r.getStatus())) active++;
            if (r.getStatus() == ReservationStatus.COMPLETED) completed++;
            if (r.getStatus() == ReservationStatus.NO_SHOW) noShows++;
            if (r.getCheckinAt() != null && r.getEndedAt() != null) {
                long seconds = Math.max(0, Duration.between(r.getCheckinAt(), r.getEndedAt()).getSeconds()
                        - r.getTotalLeaveSeconds());
                usageSeconds += seconds;
            }
        }
        int threshold = configService.getInt(ConfigService.LOW_CREDIT_THRESHOLD);
        long pendingAppeals = appealRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(a -> a.getStatus() == AppealStatus.PENDING).count();
        return new Dtos.ProfileView(user.getId(), user.getUsername(), user.getName(), user.getCreditScore(),
                threshold, user.getCreditScore() >= threshold, rows.size(), active, completed, noShows,
                usageSeconds / 60, notificationRepository.countByUserIdAndReadAtIsNull(userId), pendingAppeals);
    }
}
