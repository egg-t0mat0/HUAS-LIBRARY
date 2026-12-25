package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.domain.Notification;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void send(Long userId, String type, String title, String content, Long reservationId) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setReservationId(reservationId);
        n.setCreatedAt(LocalDateTime.now(clock));
        repository.save(n);
    }

    @Transactional(readOnly = true)
    public Dtos.NotificationsView listFor(Long userId) {
        List<Dtos.NotificationView> items = repository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::view).toList();
        return new Dtos.NotificationsView(repository.countByUserIdAndReadAtIsNull(userId), items);
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        Notification n = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("消息不存在"));
        if (n.getReadAt() == null) {
            n.setReadAt(LocalDateTime.now(clock));
            repository.save(n);
        }
    }

    @Transactional
    public void markAllRead(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        for (Notification n : repository.findByUserIdOrderByCreatedAtDesc(userId)) {
            if (n.getReadAt() == null) {
                n.setReadAt(now);
                repository.save(n);
            }
        }
    }

    private Dtos.NotificationView view(Notification n) {
        return new Dtos.NotificationView(n.getId(), n.getType(), n.getTitle(), n.getContent(),
                n.getReservationId(), n.getCreatedAt(), n.getReadAt() != null, n.getReadAt());
    }
}
