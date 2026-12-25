package com.huas.seatguard.service;

import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.AdminActionLog;
import com.huas.seatguard.repository.AdminActionLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditService {
    private final AdminActionLogRepository repository;
    private final Clock clock;

    public AuditService(AdminActionLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void log(AuthPrincipal admin, String action, Long seatId, String seatCode, Long reservationId,
                    String reason, String detail) {
        log(admin, action, seatId, seatCode, reservationId, reason, detail, LocalDateTime.now(clock));
    }

    @Transactional
    public void log(AuthPrincipal admin, String action, Long seatId, String seatCode, Long reservationId,
                    String reason, String detail, LocalDateTime now) {
        AdminActionLog log = new AdminActionLog();
        log.setAdminId(admin.userId());
        log.setAdminName(admin.name() + "（" + admin.username() + "）");
        log.setAction(action);
        log.setSeatId(seatId);
        log.setSeatCode(seatCode);
        log.setReservationId(reservationId);
        log.setReason(reason);
        log.setDetail(detail);
        log.setCreatedAt(now);
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public List<AdminActionLog> recent(int limit) {
        return repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, Math.max(1, Math.min(limit, 500))));
    }
}
