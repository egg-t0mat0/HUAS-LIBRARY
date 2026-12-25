package com.huas.seatguard.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.AdminActionLog;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AdminService {
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final AuditService auditService;
    private final Clock clock;

    public AdminService(SeatRepository seatRepository, ReservationRepository reservationRepository,
                        AuditService auditService, Clock clock) {
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Dtos.AdminSeatView> listSeats(Integer floor, Long areaId, String seatType, String statusFilter) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, List<Reservation>> activeBySeat = reservationRepository
                .findByStatusInOrderByCreatedAtDesc(new ArrayList<>(ReservationStatus.HOLDING)).stream()
                .collect(Collectors.groupingBy(r -> r.getSeat().getId()));
        List<Dtos.AdminSeatView> result = new ArrayList<>();
        for (Seat seat : seatRepository.findAllByOrderByAreaFloorAscSeatCodeAsc()) {
            if (floor != null && seat.getArea().getFloor() != floor) continue;
            if (areaId != null && !seat.getArea().getId().equals(areaId)) continue;
            if (seatType != null && !seatType.isBlank() && !seat.getSeatType().equals(seatType)) continue;
            List<Reservation> active = activeBySeat.getOrDefault(seat.getId(), List.of());
            String status;
            Reservation relevant = null;
            if (seat.isMaintenance()) {
                status = "MAINTENANCE";
            } else {
                relevant = active.stream().filter(r -> r.getStatus().isUsing()).findFirst().orElse(null);
                if (relevant == null) {
                    relevant = active.stream().filter(r -> r.getStatus() == ReservationStatus.PENDING_CHECKIN
                            && !now.isBefore(r.getStartTime()) && !now.isAfter(r.getCheckinDueAt())).findFirst().orElse(null);
                }
                if (relevant == null) {
                    status = "AVAILABLE";
                } else {
                    status = relevant.getStatus().name();
                }
            }
            if (statusFilter != null && !statusFilter.isBlank() && !status.equalsIgnoreCase(statusFilter)) {
                continue;
            }
            if (relevant == null) {
                result.add(new Dtos.AdminSeatView(seat.getId(), seat.getSeatCode(), seat.getArea().getId(),
                        seat.getArea().getName(), seat.getArea().getFloor(), seat.getSeatType(),
                        seat.isMaintenance(), status, null, null, null, null, null, null, 0, 0, null));
            } else {
                result.add(new Dtos.AdminSeatView(seat.getId(), seat.getSeatCode(), seat.getArea().getId(),
                        seat.getArea().getName(), seat.getArea().getFloor(), seat.getSeatType(),
                        seat.isMaintenance(), status, relevant.getId(), relevant.getUser().getName(),
                        relevant.getUser().getUsername(), relevant.getStartTime(), relevant.getEndTime(),
                        relevant.getCheckinAt(), relevant.getTempLeaveCount(), relevant.getMaxTempLeaveCount(),
                        relevant.getLeaveDeadline()));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Dtos.AuditLogView> logs(int limit) {
        return auditService.recent(limit).stream().map(this::view).toList();
    }

    private Dtos.AuditLogView view(AdminActionLog l) {
        return new Dtos.AuditLogView(l.getId(), l.getAdminId(), l.getAdminName(), l.getAction(), l.getSeatId(),
                l.getSeatCode(), l.getReservationId(), l.getReason(), l.getDetail(), l.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public byte[] qrPng(Long seatId) {
        Seat seat = seatRepository.findById(seatId).orElseThrow(() -> ApiException.notFound("座位不存在"));
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(seat.getQrContent(), BarcodeFormat.QR_CODE, 420, 420,
                    Map.of(EncodeHintType.CHARACTER_SET, "UTF-8", EncodeHintType.MARGIN, 2));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("生成二维码失败", e);
        }
    }

    @Transactional
    public Dtos.MessageResponse setSeatMaintenance(AuthPrincipal admin, Long seatId, boolean maintenance, String reason) {
        Seat seat = seatRepository.findByIdForUpdate(seatId)
                .orElseThrow(() -> ApiException.notFound("座位不存在"));
        if (maintenance && reservationRepository.existsBySeatIdAndStatusIn(seatId,
                new ArrayList<>(ReservationStatus.HOLDING))) {
            throw ApiException.conflict("该座位存在待签到、使用中或暂离中的预约，请先处理预约后再设为维修");
        }
        boolean before = seat.isMaintenance();
        seat.setMaintenance(maintenance);
        seatRepository.save(seat);
        String action = maintenance ? "SEAT_MAINTENANCE_ON" : "SEAT_MAINTENANCE_OFF";
        auditService.log(admin, action, seat.getId(), seat.getSeatCode(), null, reason.trim(),
                "维修状态：" + (before ? "维修" : "可用") + " → " + (maintenance ? "维修" : "可用"));
        return new Dtos.MessageResponse(maintenance ? "座位已设为维修，学生端不可预约" : "座位已恢复可用");
    }
}
