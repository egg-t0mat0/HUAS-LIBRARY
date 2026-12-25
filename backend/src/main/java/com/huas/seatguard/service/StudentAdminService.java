package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class StudentAdminService {
    private final UserRepository userRepository;
    private final CreditService creditService;
    private final AuditService auditService;
    private final Clock clock;

    public StudentAdminService(UserRepository userRepository, CreditService creditService,
                               AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.creditService = creditService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dtos.AdminCreditView getCredit(String username, int page, int size) {
        String name = username == null ? "" : username.trim();
        User user = userRepository.findByUsername(name)
                .orElseThrow(() -> ApiException.notFound("没有找到账号为 " + name + " 的学生"));
        if (user.getRole() != Role.STUDENT) {
            throw ApiException.badRequest("该账号不是学生账号");
        }
        Dtos.CreditPage p = creditService.page(user.getId(), page, size);
        return new Dtos.AdminCreditView(user.getId(), user.getUsername(), user.getName(), p.score(),
                p.threshold(), p.eligible(), p.page(), p.size(), p.totalPages(), p.totalElements(), p.records());
    }

    @Transactional
    public Dtos.AdminCreditView adjustCredit(AuthPrincipal admin, Long studentId, int delta, String reason) {
        if (delta == 0) {
            throw ApiException.badRequest("调整分值不能为 0");
        }
        if (delta < -100 || delta > 100) {
            throw ApiException.badRequest("单次调整分值应在 -100 到 100 之间");
        }
        User user = userRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> ApiException.notFound("学生不存在"));
        if (user.getRole() != Role.STUDENT) {
            throw ApiException.badRequest("只能调整学生账号的信用分");
        }
        int before = user.getCreditScore();
        String cleanReason = reason.trim();
        LocalDateTime now = LocalDateTime.now(clock);
        int actual = creditService.adjust(user, delta, "管理员手动调整：" + cleanReason, null, now);
        if (actual == 0) {
            throw ApiException.conflict("本次调整未产生变化（信用分可能已在 0–100 的边界），请检查当前分数");
        }
        auditService.log(admin, "CREDIT_ADJUST", null, null, null, "手动调整信用分：" + cleanReason,
                "学生 " + user.getName() + "（" + user.getUsername() + "）：" + before + " → "
                        + user.getCreditScore() + "，实际变化 " + (actual > 0 ? "+" : "") + actual);
        return getCredit(user.getUsername(), 0, 20);
    }
}
