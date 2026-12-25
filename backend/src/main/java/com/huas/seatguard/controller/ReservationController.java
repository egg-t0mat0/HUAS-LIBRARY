package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.ReservationService;
import com.huas.seatguard.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {
    private final ReservationService reservationService;
    private final ReviewService reviewService;

    public ReservationController(ReservationService reservationService, ReviewService reviewService) {
        this.reservationService = reservationService;
        this.reviewService = reviewService;
    }

    @PostMapping
    public Dtos.ReservationView create(@Valid @RequestBody Dtos.CreateReservationRequest body) {
        return reservationService.create(AuthContext.requireStudent().userId(), body);
    }

    @GetMapping
    public List<Dtos.ReservationView> list() {
        return reservationService.list(AuthContext.requireStudent().userId());
    }

    @GetMapping("/{id}")
    public Dtos.ReservationView detail(@PathVariable Long id) {
        return reservationService.detail(AuthContext.current().userId(), id);
    }

    @PostMapping("/{id}/cancel")
    public Dtos.ReservationView cancel(@PathVariable Long id) {
        return reservationService.cancel(AuthContext.requireStudent().userId(), id);
    }

    @PostMapping("/{id}/checkin")
    public Dtos.ReservationView checkIn(@PathVariable Long id, @Valid @RequestBody Dtos.CheckinRequest body) {
        return reservationService.checkIn(AuthContext.requireStudent().userId(), id, body.seatCode());
    }

    @PostMapping("/{id}/offline-checkin")
    public Dtos.OfflineCheckinResponse offlineCheckIn(@PathVariable Long id,
                                                     @Valid @RequestBody Dtos.OfflineCheckinRequest body) {
        return reservationService.offlineCheckIn(AuthContext.requireStudent().userId(), id,
                body.seatCode(), body.scannedAt());
    }

    @PostMapping("/{id}/leave")
    public Dtos.ReservationView leave(@PathVariable Long id) {
        return reservationService.temporaryLeave(AuthContext.requireStudent().userId(), id);
    }

    @PostMapping("/{id}/return")
    public Dtos.ReservationView returnFromLeave(@PathVariable Long id) {
        return reservationService.returnFromLeave(AuthContext.requireStudent().userId(), id);
    }

    @PostMapping("/{id}/end")
    public Dtos.ReservationView end(@PathVariable Long id) {
        return reservationService.endUse(AuthContext.requireStudent().userId(), id);
    }

    @PostMapping("/{id}/reviews")
    public Dtos.ReviewView applyReview(@PathVariable Long id, @Valid @RequestBody Dtos.ReviewApplyRequest body) {
        return reviewService.apply(AuthContext.requireStudent().userId(), id, body.reason(), body.scanTime());
    }
}
