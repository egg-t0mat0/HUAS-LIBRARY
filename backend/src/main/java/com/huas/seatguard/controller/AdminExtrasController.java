package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.AdminService;
import com.huas.seatguard.service.AnnouncementService;
import com.huas.seatguard.service.DashboardService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin")
public class AdminExtrasController {
    private final AdminService adminService;
    private final DashboardService dashboardService;
    private final AnnouncementService announcementService;

    public AdminExtrasController(AdminService adminService, DashboardService dashboardService,
                                 AnnouncementService announcementService) {
        this.adminService = adminService;
        this.dashboardService = dashboardService;
        this.announcementService = announcementService;
    }

    @GetMapping("/dashboard")
    public Dtos.DashboardView dashboard() {
        return dashboardService.dashboard();
    }

    @GetMapping("/dashboard/trend-export")
    public ResponseEntity<byte[]> exportTrend() {
        byte[] bytes = dashboardService.exportTrendCsv();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("seat-guard-trend.csv", StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    @PostMapping("/seats/{id}/maintenance")
    public Dtos.MessageResponse setMaintenance(@PathVariable Long id,
                                                @Valid @RequestBody Dtos.SeatMaintenanceRequest body) {
        return adminService.setSeatMaintenance(AuthContext.current(), id, body.maintenance(), body.reason());
    }

    @GetMapping("/announcements")
    public List<Dtos.AnnouncementView> announcements() {
        return announcementService.all();
    }

    @PostMapping("/announcements")
    public Dtos.AnnouncementView createAnnouncement(@Valid @RequestBody Dtos.AnnouncementRequest body) {
        return announcementService.create(body, AuthContext.current());
    }

    @PutMapping("/announcements/{id}")
    public Dtos.AnnouncementView updateAnnouncement(@PathVariable Long id,
                                                     @Valid @RequestBody Dtos.AnnouncementRequest body) {
        return announcementService.update(id, body, AuthContext.current());
    }

    @DeleteMapping("/announcements/{id}")
    public Dtos.MessageResponse deleteAnnouncement(@PathVariable Long id) {
        announcementService.delete(id, AuthContext.current());
        return new Dtos.MessageResponse("公告已删除");
    }
}
