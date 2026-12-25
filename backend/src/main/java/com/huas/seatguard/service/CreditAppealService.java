package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.AppealStatus;
import com.huas.seatguard.domain.CreditAppeal;
import com.huas.seatguard.domain.CreditRecord;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.CreditAppealRepository;
import com.huas.seatguard.repository.CreditRecordRepository;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class CreditAppealService {
    private final CreditAppealRepository appealRepository;
    private final CreditRecordRepository recordRepository;
    private final UserRepository userRepository;
    private final CreditService creditService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final Clock clock;

    public CreditAppealService(CreditAppealRepository appealRepository, CreditRecordRepository recordRepository,
                               UserRepository userRepository, CreditService creditService,
                               NotificationService notificationService, AuditService auditService, Clock clock) {
        this.appealRepository = appealRepository;
        this.recordRepository = recordRepository;
        this.userRepository = userRepository;
        this.creditService = creditService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public Dtos.CreditAppealView apply(Long userId, Long creditRecordId, String reason) {
        CreditRecord record = recordRepository.findById(creditRecordId)
                .orElseThrow(() -> ApiException.notFound("扣分记录不存在"));
        if (!record.getUserId().equals(userId)) {
            throw ApiException.notFound("扣分记录不存在或不属于当前用户");
        }
        if (record.getDelta() >= 0) {
            throw ApiException.badRequest("只能对扣分记录提出信用分申诉");
        }
        if (appealRepository.existsByCreditRecordId(creditRecordId)) {
            throw ApiException.conflict("该扣分记录已经提交过申诉，每条扣分记录只能申诉一次");
        }
        CreditAppeal appeal = new CreditAppeal();
        appeal.setUserId(userId);
        appeal.setCreditRecord(record);
        appeal.setReason(reason.trim());
        appeal.setStatus(AppealStatus.PENDING);
        appeal.setCreatedAt(LocalDateTime.now(clock));
        appeal.setRestoredPoints(0);
        appealRepository.save(appeal);
        return view(appeal, userRepository.findById(userId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<Dtos.CreditAppealView> listMine(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("用户不存在"));
        List<Dtos.CreditAppealView> rows = new ArrayList<>();
        for (CreditAppeal a : appealRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            rows.add(view(a, user));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<Dtos.CreditAppealView> listForAdmin(String status) {
        List<CreditAppeal> rows;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            rows = appealRepository.findAllByOrderByCreatedAtDesc();
        } else {
            AppealStatus st;
            try {
                st = AppealStatus.valueOf(status.toUpperCase());
            } catch (Exception e) {
                throw ApiException.badRequest("未知的申诉状态：" + status);
            }
            rows = new ArrayList<>(appealRepository.findByStatusOrderByCreatedAtAsc(st));
        }
        List<Dtos.CreditAppealView> result = new ArrayList<>();
        for (CreditAppeal a : rows) {
            result.add(view(a, userRepository.findById(a.getUserId()).orElse(null)));
        }
        return result;
    }

    @Transactional
    public Dtos.CreditAppealView resolve(AuthPrincipal admin, Long id, boolean approve, String note) {
        User actor = userRepository.findById(admin.userId())
                .orElseThrow(() -> ApiException.forbidden("管理员账号不存在"));
        if (!Boolean.TRUE.equals(actor.getAppealReviewer())) {
            throw ApiException.forbidden("您尚未被管理员设置为信用分申诉审核人员，不能处理申诉");
        }
        CreditAppeal appeal = appealRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("信用分申诉不存在"));
        if (appeal.getStatus() != AppealStatus.PENDING) {
            throw ApiException.conflict("该信用分申诉已经处理过，不能重复审核");
        }
        User user = userRepository.findByIdForUpdate(appeal.getUserId())
                .orElseThrow(() -> ApiException.notFound("学生不存在"));
        LocalDateTime now = LocalDateTime.now(clock);
        String cleanNote = note == null ? null : note.trim();
        if (cleanNote != null && cleanNote.isEmpty()) cleanNote = null;
        CreditRecord original = appeal.getCreditRecord();
        appeal.setResolvedAt(now);
        appeal.setResolvedBy(admin.userId());
        appeal.setAdminNote(cleanNote);
        if (approve) {
            int points = Math.max(0, -original.getDelta());
            int actual = creditService.adjust(user, points, "信用分申诉通过，返还扣分：原记录原因「"
                    + original.getReason() + "」", null, now);
            appeal.setRestoredPoints(actual);
            appeal.setStatus(AppealStatus.APPROVED);
            notificationService.send(user.getId(), "CREDIT_APPEAL_APPROVED", "信用分申诉通过",
                    "您对扣分记录“" + original.getReason() + "”的申诉已通过，返还 " + actual + " 分。"
                            + (cleanNote == null ? "" : "管理员备注：" + cleanNote), null);
            auditService.log(admin, "CREDIT_APPEAL_APPROVE", null, original.getSeatCode(), null,
                    "信用分申诉通过：" + appeal.getReason(), "申诉 #" + appeal.getId() + "，返还 " + actual + " 分");
        } else {
            appeal.setStatus(AppealStatus.REJECTED);
            notificationService.send(user.getId(), "CREDIT_APPEAL_REJECTED", "信用分申诉未通过",
                    "您对扣分记录“" + original.getReason() + "”的申诉未通过。"
                            + (cleanNote == null ? "" : "管理员备注：" + cleanNote), null);
            auditService.log(admin, "CREDIT_APPEAL_REJECT", null, original.getSeatCode(), null,
                    "信用分申诉驳回：" + appeal.getReason(), cleanNote);
        }
        appealRepository.save(appeal);
        return view(appeal, user);
    }

    @Transactional(readOnly = true)
    public List<Dtos.ReviewerView> listReviewers() {
        List<Dtos.ReviewerView> rows = new ArrayList<>();
        for (User u : userRepository.findByRole(Role.ADMIN)) {
            rows.add(new Dtos.ReviewerView(u.getId(), u.getUsername(), u.getName(),
                    Boolean.TRUE.equals(u.getAppealReviewer())));
        }
        return rows;
    }

    @Transactional
    public Dtos.ReviewerView setReviewer(AuthPrincipal actor, Long userId, boolean reviewer) {
        if (!"admin".equals(actor.username())) {
            throw ApiException.forbidden("只有主管理员 admin 可以设置申诉审核人员");
        }
        User target = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ApiException.notFound("管理员账号不存在"));
        if (target.getRole() != Role.ADMIN) {
            throw ApiException.badRequest("只能把管理员账号设为信用分申诉审核人员");
        }
        boolean currently = Boolean.TRUE.equals(target.getAppealReviewer());
        if (currently == reviewer) {
            return new Dtos.ReviewerView(target.getId(), target.getUsername(), target.getName(), reviewer);
        }
        if (!reviewer) {
            long remaining = userRepository.findByRole(Role.ADMIN).stream()
                    .filter(u -> !u.getId().equals(target.getId()))
                    .filter(u -> Boolean.TRUE.equals(u.getAppealReviewer())).count();
            if (remaining == 0) {
                throw ApiException.conflict("至少需要保留一名信用分申诉审核人员，不能取消最后一名审核员");
            }
        }
        target.setAppealReviewer(reviewer);
        userRepository.save(target);
        auditService.log(actor, "APPEAL_REVIEWER_SET", null, null, null,
                (reviewer ? "指定信用分申诉审核人员：" : "取消信用分申诉审核人员：")
                        + target.getName() + "（" + target.getUsername() + "）",
                "由主管理员设置");
        return new Dtos.ReviewerView(target.getId(), target.getUsername(), target.getName(), reviewer);
    }

    private Dtos.CreditAppealView view(CreditAppeal a, User user) {
        CreditRecord r = a.getCreditRecord();
        return new Dtos.CreditAppealView(a.getId(), a.getUserId(), user == null ? null : user.getName(),
                user == null ? null : user.getUsername(), r.getId(), r.getDelta(), r.getReason(),
                r.getSeatCode(), r.getCreatedAt(), a.getReason(), a.getStatus().name(), a.getCreatedAt(),
                a.getResolvedAt(), a.getAdminNote(), a.getRestoredPoints());
    }
}
