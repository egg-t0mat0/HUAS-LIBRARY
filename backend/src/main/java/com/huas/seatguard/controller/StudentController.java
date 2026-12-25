package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.CreditService;
import com.huas.seatguard.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class StudentController {
    private final CreditService creditService;
    private final NotificationService notificationService;

    public StudentController(CreditService creditService, NotificationService notificationService) {
        this.creditService = creditService;
        this.notificationService = notificationService;
    }

    @GetMapping("/credit")
    public Dtos.CreditPage credit(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return creditService.page(AuthContext.current().userId(), page, size);
    }

    @GetMapping("/notifications")
    public Dtos.NotificationsView notifications() {
        return notificationService.listFor(AuthContext.current().userId());
    }

    @PostMapping("/notifications/{id}/read")
    public Dtos.MessageResponse read(@PathVariable Long id) {
        notificationService.markRead(AuthContext.current().userId(), id);
        return new Dtos.MessageResponse("已读");
    }

    @PostMapping("/notifications/read-all")
    public Dtos.MessageResponse readAll() {
        notificationService.markAllRead(AuthContext.current().userId());
        return new Dtos.MessageResponse("已全部标为已读");
    }
}
