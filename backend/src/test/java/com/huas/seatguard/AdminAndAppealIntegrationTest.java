package com.huas.seatguard;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.CreditRecord;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.CreditRecordRepository;
import com.huas.seatguard.repository.SeatRepository;
import com.huas.seatguard.repository.UserRepository;
import com.huas.seatguard.service.AdminService;
import com.huas.seatguard.service.AnnouncementService;
import com.huas.seatguard.service.AuthService;
import com.huas.seatguard.service.CreditAppealService;
import com.huas.seatguard.service.DashboardService;
import com.huas.seatguard.service.NotificationService;
import com.huas.seatguard.service.ProfileService;
import com.huas.seatguard.service.ReportService;
import com.huas.seatguard.service.SeatQueryService;
import com.huas.seatguard.service.StudentAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestClockConfig.class)
class AdminAndAppealIntegrationTest {
    @Autowired MutableClock clock;
    @Autowired UserRepository userRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired CreditRecordRepository recordRepository;
    @Autowired AdminService adminService;
    @Autowired AnnouncementService announcementService;
    @Autowired DashboardService dashboardService;
    @Autowired NotificationService notificationService;
    @Autowired ProfileService profileService;
    @Autowired ReportService reportService;
    @Autowired StudentAdminService studentAdminService;
    @Autowired CreditAppealService appealService;
    @Autowired SeatQueryService seatQueryService;
    @Autowired AuthService authService;

    private AuthPrincipal admin() {
        User a = userRepository.findByUsername("admin").orElseThrow();
        return new AuthPrincipal(a.getId(), a.getUsername(), a.getName(), Role.ADMIN);
    }

    @Test
    void adminCanMaintainSeatPublishAnnouncementAndSeeDashboard() {
        clock.set(LocalDateTime.of(2026, 12, 24, 9, 30));
        Dtos.DashboardView before = dashboardService.dashboard();
        assertEquals(320, before.totalSeats());
        assertTrue(before.availableSeats() <= 320);
        assertEquals(7, before.trend().size());
        assertEquals(LocalDate.of(2026, 12, 24), before.trend().get(6).date());
        String trendCsv = new String(dashboardService.exportTrendCsv(), StandardCharsets.UTF_8);
        assertTrue(trendCsv.contains("日期,预约数,签到数,爽约数"));

        Seat seat = seatRepository.findAllByOrderByAreaFloorAscSeatCodeAsc().stream()
                .filter(s -> !s.isMaintenance()).findFirst().orElseThrow();
        Long seatId = seat.getId();
        adminService.setSeatMaintenance(admin(), seatId, true, "演示：临时设备检修关闭");
        Dtos.SeatView closed = seatQueryService.list(null, null, null, null, null).stream()
                .filter(s -> s.id().equals(seatId)).findFirst().orElseThrow();
        assertEquals("MAINTENANCE", closed.status());
        assertFalse(closed.bookableForRange());
        Dtos.DashboardView during = dashboardService.dashboard();
        assertTrue(during.maintenanceSeats() >= 1);
        assertEquals(before.availableSeats() - 1, during.availableSeats());

        Dtos.AnnouncementView announcement = announcementService.create(
                new Dtos.AnnouncementRequest("考试周开放时间提醒（演示）", "考试周请提前预约并按预约时段到座签到。", true), admin());
        assertTrue(announcementService.published().stream().anyMatch(a -> a.id().equals(announcement.id())));
        Dtos.AnnouncementView hidden = announcementService.update(announcement.id(),
                new Dtos.AnnouncementRequest(announcement.title(), announcement.content(), false), admin());
        assertFalse(hidden.published());
        assertFalse(announcementService.published().stream().anyMatch(a -> a.id().equals(announcement.id())));
        announcementService.delete(announcement.id(), admin());
        assertTrue(announcementService.all().stream().noneMatch(a -> a.id().equals(announcement.id())));

        adminService.setSeatMaintenance(admin(), seatId, false, "演示：检修完成恢复可用");
        Dtos.SeatView restored = seatQueryService.list(null, null, null, null, null).stream()
                .filter(s -> s.id().equals(seatId)).findFirst().orElseThrow();
        assertEquals("AVAILABLE", restored.status());
        assertTrue(restored.bookableForRange());
    }

    @Test
    void adminCanQueryAndManuallyAdjustStudentCredit() {
        clock.set(LocalDateTime.of(2026, 12, 24, 9, 35));
        Dtos.AdminCreditView before = studentAdminService.getCredit("202514060321", 0, 20);
        assertEquals(100, before.creditScore());
        Dtos.AdminCreditView after = studentAdminService.adjustCredit(admin(), before.userId(), -5,
                "演示：未按要求整理桌面提醒");
        assertEquals(95, after.creditScore());
        assertTrue(after.records().stream().anyMatch(r -> r.delta() == -5 && r.reason().contains("管理员手动调整")));
        Dtos.AdminCreditView restored = studentAdminService.adjustCredit(admin(), before.userId(), 5,
                "演示：撤销提醒扣分");
        assertEquals(100, restored.creditScore());
    }

    @Test
    void studentCanAppealDeductionAndAdminApprovalRestoresPoints() {
        clock.set(LocalDateTime.of(2026, 12, 24, 9, 40));
        User student = userRepository.findByUsername("202514060323").orElseThrow();
        student.setCreditScore(60);
        userRepository.save(student);
        CreditRecord deduction = new CreditRecord();
        deduction.setUserId(student.getId());
        deduction.setDelta(-5);
        deduction.setBalanceAfter(60);
        deduction.setReason("测试：一次已扣分的爽约");
        deduction.setCreatedAt(LocalDateTime.of(2026, 12, 24, 9, 0));
        recordRepository.save(deduction);
        Dtos.CreditAppealView applied = appealService.apply(student.getId(), deduction.getId(),
                "演示：当时设备断网，实际已在座位扫码，申请核实。");
        assertEquals("PENDING", applied.status());
        assertEquals(-5, applied.originalDelta());
        AuthPrincipal admin = admin();
        User staff = userRepository.findByUsername("staff01").orElseThrow();
        AuthPrincipal staffPrincipal = new AuthPrincipal(staff.getId(), staff.getUsername(), staff.getName(), Role.ADMIN);
        ApiException notReviewer = assertThrows(ApiException.class,
                () -> appealService.resolve(staffPrincipal, applied.id(), true, "未授权处理"));
        assertTrue(notReviewer.getMessage().contains("尚未被管理员设置"));
        Dtos.ReviewerView assigned = appealService.setReviewer(admin, staff.getId(), true);
        assertTrue(assigned.reviewer());
        assertTrue(appealService.listReviewers().stream()
                .anyMatch(v -> v.userId().equals(staff.getId()) && v.reviewer()));
        Dtos.CreditAppealView resolved = appealService.resolve(staffPrincipal, applied.id(), true, "核实情况属实，返还扣分。");
        assertEquals("APPROVED", resolved.status());
        assertEquals(5, resolved.restoredPoints());
        assertEquals(65, userRepository.findById(student.getId()).orElseThrow().getCreditScore());
        ApiException duplicate = assertThrows(ApiException.class,
                () -> appealService.apply(student.getId(), deduction.getId(), "再次申诉"));
        assertTrue(duplicate.getMessage().contains("只能申诉一次"));
    }

    @Test
    void studentProfileNotificationsAndReportCsvWork() {
        clock.set(LocalDateTime.of(2026, 12, 24, 9, 45));
        User student = userRepository.findByUsername("202514060323").orElseThrow();
        Dtos.ProfileView first = profileService.profile(student.getId());
        assertEquals("赵同学", first.name());
        assertEquals("202514060323", first.username());
        assertEquals(0, first.totalReservations());
        assertEquals(0, first.activeReservations());
        notificationService.send(student.getId(), "TEST", "测试消息", "这是一条用于验证未读与已读的消息。", null);
        Dtos.NotificationsView list = notificationService.listFor(student.getId());
        assertTrue(list.unreadCount() >= 1);
        Dtos.NotificationView latest = list.items().stream().filter(n -> "测试消息".equals(n.title()))
                .findFirst().orElseThrow();
        assertFalse(latest.read());
        notificationService.markRead(student.getId(), latest.id());
        Dtos.NotificationsView afterRead = notificationService.listFor(student.getId());
        assertTrue(afterRead.items().stream().filter(n -> n.id().equals(latest.id())).findFirst().orElseThrow().read());
        assertTrue(profileService.profile(student.getId()).unreadCount() < list.unreadCount());
        notificationService.send(student.getId(), "TEST2", "未读消息", "验证全部已读。", null);
        notificationService.markAllRead(student.getId());
        assertEquals(0, notificationService.listFor(student.getId()).unreadCount());
        String reportCsv = new String(reportService.exportCsv("DAY", LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 24)), StandardCharsets.UTF_8);
        assertTrue(reportCsv.contains("成功签到使用次数"));
        assertTrue(reportCsv.contains("2026-12-24"));
    }
}
