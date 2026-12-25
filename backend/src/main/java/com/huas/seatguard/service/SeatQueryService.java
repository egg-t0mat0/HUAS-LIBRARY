package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.config.AppProperties;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.domain.SeatTypes;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.ReadingAreaRepository;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class SeatQueryService {
    private final SeatRepository seatRepository;
    private final ReadingAreaRepository areaRepository;
    private final ReservationRepository reservationRepository;
    private final AppProperties properties;
    private final Clock clock;

    public SeatQueryService(SeatRepository seatRepository, ReadingAreaRepository areaRepository,
                            ReservationRepository reservationRepository, AppProperties properties, Clock clock) {
        this.seatRepository = seatRepository;
        this.areaRepository = areaRepository;
        this.reservationRepository = reservationRepository;
        this.properties = properties;
        this.clock = clock;
    }

    private List<ReservationStatus> holding() {
        return new ArrayList<>(ReservationStatus.HOLDING);
    }

    @Transactional(readOnly = true)
    public Dtos.SeatFilters filters() {
        List<Dtos.ReadingAreaView> areas = areaRepository.findAllByOrderByFloorAsc().stream()
                .map(a -> new Dtos.ReadingAreaView(a.getId(), a.getName(), a.getFloor())).toList();
        List<Integer> floors = areas.stream().map(Dtos.ReadingAreaView::floor).distinct().sorted().toList();
        return new Dtos.SeatFilters(floors, areas, SeatTypes.ALL,
                properties.getOpeningStart().toString(), properties.getOpeningEnd().toString());
    }

    @Transactional(readOnly = true)
    public List<Dtos.SeatView> list(Integer floor, Long areaId, String seatType,
                                    LocalDateTime startTime, LocalDateTime endTime) {
        if ((startTime == null) != (endTime == null)) {
            throw ApiException.badRequest("开始时间和结束时间必须同时提供");
        }
        boolean hasRange = startTime != null && endTime != null;
        if (hasRange && !endTime.isAfter(startTime)) {
            throw ApiException.badRequest("结束时间必须晚于开始时间");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, List<Reservation>> activeBySeat = reservationRepository
                .findByStatusInOrderByCreatedAtDesc(holding()).stream()
                .collect(Collectors.groupingBy(r -> r.getSeat().getId()));
        List<Dtos.SeatView> result = new ArrayList<>();
        for (Seat seat : seatRepository.findAllByOrderByAreaFloorAscSeatCodeAsc()) {
            if (floor != null && seat.getArea().getFloor() != floor) continue;
            if (areaId != null && !seat.getArea().getId().equals(areaId)) continue;
            if (seatType != null && !seatType.isBlank() && !seatType.equals(seat.getSeatType())) continue;
            List<Reservation> active = activeBySeat.getOrDefault(seat.getId(), List.of());
            String status = realtimeStatus(seat, active, now);
            boolean bookable;
            if (hasRange) {
                boolean blockedByCurrentUse = active.stream().anyMatch(r -> r.getStatus().isUsing());
                boolean blockedByOverlap = active.stream().anyMatch(r ->
                        r.getStartTime().isBefore(endTime) && r.getEndTime().isAfter(startTime));
                bookable = !seat.isMaintenance() && !blockedByCurrentUse && !blockedByOverlap;
            } else {
                bookable = "AVAILABLE".equals(status);
            }
            result.add(new Dtos.SeatView(seat.getId(), seat.getSeatCode(), seat.getArea().getId(),
                    seat.getArea().getName(), seat.getArea().getFloor(), seat.getSeatType(),
                    seat.isMaintenance(), status, bookable));
        }
        return result;
    }

    public static String realtimeStatus(Seat seat, List<Reservation> active, LocalDateTime now) {
        if (seat.isMaintenance()) {
            return "MAINTENANCE";
        }
        Reservation using = active.stream().filter(r -> r.getStatus().isUsing()).findFirst().orElse(null);
        if (using != null) {
            return using.getStatus() == ReservationStatus.TEMPORARY_LEAVE ? "TEMPORARY_LEAVE" : "IN_USE";
        }
        boolean currentlyWaiting = active.stream().anyMatch(r -> r.getStatus() == ReservationStatus.PENDING_CHECKIN
                && !now.isBefore(r.getStartTime()) && !now.isAfter(r.getCheckinDueAt()));
        return currentlyWaiting ? "RESERVED" : "AVAILABLE";
    }
}
