package com.huas.seatguard.service;

import com.huas.seatguard.domain.AppealStatus;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.ReviewStatus;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.CreditAppealRepository;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.ReviewRequestRepository;
import com.huas.seatguard.repository.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final ReviewRequestRepository reviewRepository;
    private final CreditAppealRepository appealRepository;
    private final Clock clock;

    public DashboardService(SeatRepository seatRepository, ReservationRepository reservationRepository,
                            ReviewRequestRepository reviewRepository, CreditAppealRepository appealRepository,
                            Clock clock) {
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.reviewRepository = reviewRepository;
        this.appealRepository = appealRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dtos.DashboardView dashboard() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        List<Seat> seats = seatRepository.findAll();
        List<Reservation> active = reservationRepository
                .findByStatusInOrderByCreatedAtDesc(new ArrayList<>(ReservationStatus.HOLDING));
        Map<Long, List<Reservation>> bySeat = active.stream().collect(Collectors.groupingBy(r -> r.getSeat().getId()));
        int maintenance = 0;
        int available = 0;
        for (Seat seat : seats) {
            if (seat.isMaintenance()) {
                maintenance++;
                continue;
            }
            List<Reservation> list = bySeat.getOrDefault(seat.getId(), List.of());
            if ("AVAILABLE".equals(SeatQueryService.realtimeStatus(seat, list, now))) {
                available++;
            }
        }
        long todayReservations = 0, todayCheckins = 0, todayNoShows = 0, inUse = 0, tempLeave = 0;
        List<Reservation> allReservations = reservationRepository.findAll();
        for (Reservation r : allReservations) {
            LocalDate startDate = r.getStartTime().toLocalDate();
            if (startDate.equals(today)) {
                todayReservations++;
                if (r.getStatus() == ReservationStatus.NO_SHOW) todayNoShows++;
            }
            if (r.getCheckinAt() != null && r.getCheckinAt().toLocalDate().equals(today)) todayCheckins++;
            if (r.getStatus() == ReservationStatus.IN_USE) inUse++;
            if (r.getStatus() == ReservationStatus.TEMPORARY_LEAVE) tempLeave++;
        }
        long pendingOffline = reviewRepository.findByStatusOrderByCreatedAtAsc(ReviewStatus.PENDING).size();
        long pendingAppeals = appealRepository.findByStatusOrderByCreatedAtAsc(AppealStatus.PENDING).size();
        List<Dtos.DashboardTrendPoint> trend = new ArrayList<>();
        for (int daysAgo = 6; daysAgo >= 0; daysAgo--) {
            LocalDate day = today.minusDays(daysAgo);
            long reservations = 0, checkins = 0, noShows = 0;
            for (Reservation r : allReservations) {
                if (r.getStartTime().toLocalDate().equals(day)) {
                    reservations++;
                    if (r.getStatus() == ReservationStatus.NO_SHOW) noShows++;
                }
                if (r.getCheckinAt() != null && r.getCheckinAt().toLocalDate().equals(day)) checkins++;
            }
            trend.add(new Dtos.DashboardTrendPoint(day, reservations, checkins, noShows));
        }
        return new Dtos.DashboardView(seats.size(), maintenance, available, todayReservations, todayCheckins,
                todayNoShows, inUse, tempLeave, pendingOffline, pendingAppeals, trend);
    }

    @Transactional(readOnly = true)
    public byte[] exportTrendCsv() {
        Dtos.DashboardView d = dashboard();
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("日期,预约数,签到数,爽约数\r\n");
        for (Dtos.DashboardTrendPoint p : d.trend()) {
            sb.append(p.date()).append(',').append(p.reservations()).append(',')
                    .append(p.checkins()).append(',').append(p.noShows()).append("\r\n");
        }
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
