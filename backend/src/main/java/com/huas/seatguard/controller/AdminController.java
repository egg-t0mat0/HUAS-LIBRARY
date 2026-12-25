package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.AdminService;
import com.huas.seatguard.service.ConfigService;
import com.huas.seatguard.service.HotPeriodService;
import com.huas.seatguard.service.ReportService;
import com.huas.seatguard.service.ReservationService;
import com.huas.seatguard.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService adminService;
    private final ConfigService configService;
    private final HotPeriodService hotPeriodService;
    private final ReviewService reviewService;
    private final ReportService reportService;
    private final ReservationService reservationService;
    private final Clock clock;

    public AdminController(AdminService adminService, ConfigService configService,
                           HotPeriodService hotPeriodService, ReviewService reviewService,
                           ReportService reportService, ReservationService reservationService, Clock clock) {
        this.adminService = adminService;
        this.configService = configService;
        this.hotPeriodService = hotPeriodService;
        this.reviewService = reviewService;
        this.reportService = reportService;
        this.reservationService = reservationService;
        this.clock = clock;
    }

    @GetMapping("/seats")
    public List<Dtos.AdminSeatView> seats(@RequestParam(required = false) Integer floor,
                                           @RequestParam(required = false) Long areaId,
                                           @RequestParam(required = false) String type,
                                           @RequestParam(required = false) String status) {
        return adminService.listSeats(floor, areaId, type, status);
    }

    @GetMapping("/seats/{id}/qr")
    public ResponseEntity<byte[]> qr(@PathVariable Long id) {
        byte[] png = adminService.qrPng(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentDisposition(ContentDisposition.inline().filename("seat-" + id + ".png").build());
        return new ResponseEntity<>(png, headers, org.springframework.http.HttpStatus.OK);
    }

    @PostMapping("/reservations/{id}/force-release")
    public Dtos.ReservationView forceRelease(@PathVariable Long id,
                                             @Valid @RequestBody Dtos.ForceReleaseRequest body) {
        return reservationService.adminForceRelease(AuthContext.current(), id, body.reason(), body.confirmed());
    }

    @GetMapping("/logs")
    public List<Dtos.AuditLogView> logs(@RequestParam(defaultValue = "100") int limit) {
        return adminService.logs(limit);
    }

    @GetMapping("/config")
    public List<Dtos.ConfigView> config() {
        return configService.list();
    }

    @PutMapping("/config")
    public List<Dtos.ConfigView> updateConfig(@Valid @RequestBody Dtos.ConfigUpdateRequest body) {
        return configService.update(body.values(), AuthContext.current());
    }

    @GetMapping("/hot-periods")
    public List<Dtos.HotPeriodView> hotPeriods() {
        return hotPeriodService.list();
    }

    @PostMapping("/hot-periods")
    public Dtos.HotPeriodView createHotPeriod(@Valid @RequestBody Dtos.HotPeriodRequest body) {
        return hotPeriodService.create(body, AuthContext.current());
    }

    @PutMapping("/hot-periods/{id}")
    public Dtos.HotPeriodView updateHotPeriod(@PathVariable Long id,
                                               @Valid @RequestBody Dtos.HotPeriodRequest body) {
        return hotPeriodService.update(id, body, AuthContext.current());
    }

    @DeleteMapping("/hot-periods/{id}")
    public Dtos.MessageResponse deleteHotPeriod(@PathVariable Long id) {
        hotPeriodService.delete(id, AuthContext.current());
        return new Dtos.MessageResponse("热门时段已删除");
    }

    @GetMapping("/reviews")
    public List<Dtos.ReviewView> reviews(@RequestParam(defaultValue = "ALL") String status) {
        return reviewService.listForAdmin(status);
    }

    @PostMapping("/reviews/{id}/resolve")
    public Dtos.ReviewView resolveReview(@PathVariable Long id,
                                         @Valid @RequestBody Dtos.ReviewResolveRequest body) {
        return reviewService.resolve(AuthContext.current(), id, body.approve(), body.note());
    }

    @GetMapping("/reports")
    public Dtos.ReportResponse report(@RequestParam(defaultValue = "DAY") String granularity,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        return reportService.report(granularity, from == null ? today.minusDays(6) : from,
                to == null ? today : to);
    }

    @GetMapping("/reports/export")
    public ResponseEntity<byte[]> exportReport(@RequestParam(defaultValue = "DAY") String granularity,
                                                @RequestParam(required = false)
                                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @RequestParam(required = false)
                                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        LocalDate f = from == null ? today.minusDays(6) : from;
        LocalDate t = to == null ? today : to;
        byte[] bytes = reportService.exportExcel(granularity, f, t);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("seat-guard-report-" + granularity.toLowerCase() + "-" + f + "-" + t + ".xlsx",
                        StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(bytes, headers, org.springframework.http.HttpStatus.OK);
    }

    @GetMapping("/reports/export-csv")
    public ResponseEntity<byte[]> exportReportCsv(@RequestParam(defaultValue = "DAY") String granularity,
                                                   @RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                   @RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        LocalDate f = from == null ? today.minusDays(6) : from;
        LocalDate t = to == null ? today : to;
        byte[] bytes = reportService.exportCsv(granularity, f, t);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("seat-guard-report-" + granularity.toLowerCase() + "-" + f + "-" + t + ".csv",
                        StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(bytes, headers, org.springframework.http.HttpStatus.OK);
    }
}
