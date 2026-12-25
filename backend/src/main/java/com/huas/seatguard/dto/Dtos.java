package com.huas.seatguard.dto;

import com.huas.seatguard.domain.ReviewStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class Dtos {
    private Dtos() {}

    public record MessageResponse(String message) {}

    public record LoginRequest(@NotBlank(message = "请输入账号") String username,
                               @NotBlank(message = "请输入密码") String password) {}

    public record UserView(Long id, String username, String name, String role, int creditScore) {}

    public record LoginResponse(String token, UserView user) {}

    public record ReadingAreaView(Long id, String name, int floor) {}

    public record SeatFilters(List<Integer> floors, List<ReadingAreaView> areas,
                              List<String> seatTypes, String openingStart, String openingEnd) {}

    public record SeatView(Long id, String seatCode, Long areaId, String areaName, int floor,
                           String seatType, boolean maintenance, String status, boolean bookableForRange) {}

    public record CreateReservationRequest(@NotNull(message = "请选择座位") Long seatId,
                                           @NotNull(message = "请选择开始时间") LocalDateTime startTime,
                                           @NotNull(message = "请选择结束时间") LocalDateTime endTime) {}

    public record CheckinRequest(@NotBlank(message = "座位二维码不能为空") String seatCode) {}

    public record OfflineCheckinRequest(@NotBlank(message = "座位二维码不能为空") String seatCode,
                                        @NotNull(message = "缺少离线扫码时间") LocalDateTime scannedAt) {}

    public record OfflineCheckinResponse(boolean accepted, String message, boolean canApplyReview,
                                         ReservationView reservation) {}

    public record ReservationView(Long id, Long seatId, String seatCode, String areaName, int floor,
                                  String seatType, LocalDateTime startTime, LocalDateTime endTime,
                                  String status, LocalDateTime createdAt, LocalDateTime checkinDueAt,
                                  LocalDateTime checkinAt, String checkinMethod, int checkinWindowMinutes,
                                  int tempLeaveCount, int maxTempLeaveCount, int tempLeaveMinutes,
                                  LocalDateTime leaveDeadline, LocalDateTime endedAt, String endReason,
                                  int creditDeducted, boolean startReminderSent, boolean canCancel,
                                  boolean canCheckin, boolean canTempLeave, boolean canReturn,
                                  boolean canEnd, ReviewView latestReview,
                                  List<OfflineScanView> offlineScans) {}

    public record ReviewApplyRequest(@NotBlank(message = "请填写复核原因")
                                     @Size(max = 1000, message = "复核原因最多 1000 字") String reason,
                                     LocalDateTime scanTime) {}

    public record ReviewResolveRequest(@NotNull(message = "请选择通过或驳回") Boolean approve,
                                       @Size(max = 1000, message = "审核意见最多 1000 字") String note) {}

    public record OfflineScanView(Long id, String seatCode, LocalDateTime scannedAt,
                                  LocalDateTime receivedAt, String result, String message) {}

    public record ReviewView(Long id, Long reservationId, String reservationStatus, String seatCode,
                             Long applicantUserId, String applicantName, String applicantUsername,
                             String reason, LocalDateTime scanTime, LocalDateTime createdAt,
                             ReviewStatus status, LocalDateTime resolvedAt, String adminNote,
                             List<OfflineScanView> offlineScans) {}

    public record CreditRecordView(Long id, int delta, int balanceAfter, String reason,
                                   String seatCode, LocalDateTime createdAt) {}

    public record CreditPage(int score, int threshold, boolean eligible, int page, int size,
                             int totalPages, long totalElements, List<CreditRecordView> records) {}

    public record AdminCreditView(Long userId, String username, String name, int creditScore,
                                  int threshold, boolean eligible, int page, int size,
                                  int totalPages, long totalElements, List<CreditRecordView> records) {}

    public record CreditAdjustRequest(@NotNull(message = "请输入调整分值") Integer delta,
                                      @NotBlank(message = "请填写调整原因")
                                      @Size(max = 240, message = "原因最多 240 字") String reason) {}

    public record CreditAppealRequest(@NotNull(message = "请选择要申诉的扣分记录") Long creditRecordId,
                                      @NotBlank(message = "请填写申诉原因")
                                      @Size(max = 1000, message = "申诉原因最多 1000 字") String reason) {}

    public record CreditAppealResolveRequest(@NotNull(message = "请选择通过或驳回") Boolean approve,
                                             @Size(max = 1000, message = "审核意见最多 1000 字") String note) {}

    public record ReviewerAssignmentRequest(@NotNull(message = "请选择是否设为审核员") Boolean reviewer) {}

    public record ReviewerView(Long userId, String username, String name, boolean reviewer) {}

    public record CreditAppealView(Long id, Long userId, String studentName, String studentUsername,
                                   Long creditRecordId, int originalDelta, String originalReason,
                                   String originalSeatCode, LocalDateTime originalCreatedAt,
                                   String reason, String status, LocalDateTime createdAt,
                                   LocalDateTime resolvedAt, String adminNote, int restoredPoints) {}

    public record SeatMaintenanceRequest(@NotNull(message = "请选择座位状态") Boolean maintenance,
                                         @NotBlank(message = "请填写原因")
                                         @Size(max = 300, message = "原因最多 300 字") String reason) {}

    public record AnnouncementRequest(@NotBlank(message = "请填写公告标题")
                                      @Size(max = 120, message = "标题最多 120 字") String title,
                                      @NotBlank(message = "请填写公告正文")
                                      @Size(max = 3000, message = "正文最多 3000 字") String content,
                                      Boolean published) {}

    public record AnnouncementView(Long id, String title, String content, boolean published,
                                   String createdByName, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record DashboardView(int totalSeats, int maintenanceSeats, int availableSeats,
                                long todayReservations, long todayCheckins, long todayNoShows,
                                long currentInUse, long currentTemporaryLeave,
                                long pendingOfflineReviews, long pendingCreditAppeals,
                                List<DashboardTrendPoint> trend) {}

    public record DashboardTrendPoint(LocalDate date, long reservations, long checkins, long noShows) {}

    public record ProfileView(Long userId, String username, String name, int creditScore, int threshold,
                              boolean eligible, long totalReservations, long activeReservations,
                              long completedSessions, long noShowCount, long totalUsageMinutes,
                              long unreadCount, long pendingAppeals) {}

    public record NotificationView(Long id, String type, String title, String content,
                                   Long reservationId, LocalDateTime createdAt, boolean read,
                                   LocalDateTime readAt) {}

    public record NotificationsView(long unreadCount, List<NotificationView> items) {}

    public record HotPeriodRequest(@NotBlank(message = "请填写时段名称")
                                   @Size(max = 80, message = "名称最多 80 字") String name,
                                   Long areaId, String seatType,
                                   @NotNull(message = "请选择开始时间") LocalTime startTime,
                                   @NotNull(message = "请选择结束时间") LocalTime endTime,
                                   @NotEmpty(message = "请选择生效星期") List<Integer> daysOfWeek,
                                   Boolean enabled) {}

    public record HotPeriodView(Long id, String name, Long areaId, String areaName, String seatType,
                                LocalTime startTime, LocalTime endTime, List<Integer> daysOfWeek,
                                boolean enabled, LocalDateTime createdAt) {}

    public record ConfigView(String configKey, String configValue, String description,
                             LocalDateTime updatedAt) {}

    public record ConfigUpdateRequest(@NotEmpty(message = "配置不能为空") java.util.Map<String, String> values) {}

    public record ForceReleaseRequest(@NotBlank(message = "请填写强制释放原因")
                                      @Size(max = 1000, message = "原因最多 1000 字") String reason,
                                      @NotNull(message = "请确认强制释放") Boolean confirmed) {}

    public record AdminSeatView(Long seatId, String seatCode, Long areaId, String areaName, int floor,
                                String seatType, boolean maintenance, String status,
                                Long activeReservationId, String holderName, String holderUsername,
                                LocalDateTime startTime, LocalDateTime endTime, LocalDateTime checkinAt,
                                int tempLeaveCount, int maxTempLeaveCount, LocalDateTime leaveDeadline) {}

    public record AuditLogView(Long id, Long adminId, String adminName, String action, Long seatId,
                               String seatCode, Long reservationId, String reason, String detail,
                               LocalDateTime createdAt) {}

    public record ReportRow(LocalDate periodStart, LocalDate periodEnd, String label,
                            long successfulCheckins, double seatTurnoverRate,
                            long dueReservations, long checkedInReservations, double checkinRate,
                            long noShows, double noShowRate,
                            long cancelledBeforeStart, long allReservations, double cancelRate,
                            long endedSessions, double avgSeatDurationMinutes) {}

    public record ReportResponse(String granularity, LocalDate from, LocalDate to, int availableSeatCount,
                                 LocalDateTime generatedAt, List<ReportRow> rows) {}
}
