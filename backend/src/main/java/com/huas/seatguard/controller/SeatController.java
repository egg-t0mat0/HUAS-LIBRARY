package com.huas.seatguard.controller;

import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.SeatQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/seats")
public class SeatController {
    private final SeatQueryService seatQueryService;

    public SeatController(SeatQueryService seatQueryService) {
        this.seatQueryService = seatQueryService;
    }

    @GetMapping
    public List<Dtos.SeatView> list(@RequestParam(required = false) Integer floor,
                                    @RequestParam(required = false) Long areaId,
                                    @RequestParam(required = false) String type,
                                    @RequestParam(required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
                                    @RequestParam(required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        return seatQueryService.list(floor, areaId, type, startTime, endTime);
    }

    @GetMapping("/filters")
    public Dtos.SeatFilters filters() {
        return seatQueryService.filters();
    }
}
