package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.Announcement;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.AnnouncementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AnnouncementService {
    private final AnnouncementRepository repository;
    private final AuditService auditService;
    private final Clock clock;

    public AnnouncementService(AnnouncementRepository repository, AuditService auditService, Clock clock) {
        this.repository = repository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Dtos.AnnouncementView> published() {
        return repository.findByPublishedTrueOrderByCreatedAtDesc().stream().limit(10).map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<Dtos.AnnouncementView> all() {
        return repository.findAllByOrderByCreatedAtDesc().stream().map(this::view).toList();
    }

    @Transactional
    public Dtos.AnnouncementView create(Dtos.AnnouncementRequest req, AuthPrincipal admin) {
        LocalDateTime now = LocalDateTime.now(clock);
        Announcement a = new Announcement();
        a.setTitle(req.title().trim());
        a.setContent(req.content().trim());
        a.setPublished(req.published() == null || req.published());
        a.setCreatedByName(admin.name());
        a.setCreatedAt(now);
        a.setUpdatedAt(now);
        repository.save(a);
        auditService.log(admin, "ANNOUNCEMENT_CREATE", null, null, null,
                "发布公告：" + a.getTitle(), "公告 #" + a.getId());
        return view(a);
    }

    @Transactional
    public Dtos.AnnouncementView update(Long id, Dtos.AnnouncementRequest req, AuthPrincipal admin) {
        Announcement a = repository.findById(id).orElseThrow(() -> ApiException.notFound("公告不存在"));
        a.setTitle(req.title().trim());
        a.setContent(req.content().trim());
        a.setPublished(req.published() != null && req.published());
        a.setUpdatedAt(LocalDateTime.now(clock));
        repository.save(a);
        auditService.log(admin, "ANNOUNCEMENT_UPDATE", null, null, null,
                "修改公告：" + a.getTitle(), a.isPublished() ? "已发布" : "未发布");
        return view(a);
    }

    @Transactional
    public void delete(Long id, AuthPrincipal admin) {
        Announcement a = repository.findById(id).orElseThrow(() -> ApiException.notFound("公告不存在"));
        auditService.log(admin, "ANNOUNCEMENT_DELETE", null, null, null,
                "删除公告：" + a.getTitle(), "公告 #" + a.getId());
        repository.delete(a);
    }

    private Dtos.AnnouncementView view(Announcement a) {
        return new Dtos.AnnouncementView(a.getId(), a.getTitle(), a.getContent(), a.isPublished(),
                a.getCreatedByName(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
