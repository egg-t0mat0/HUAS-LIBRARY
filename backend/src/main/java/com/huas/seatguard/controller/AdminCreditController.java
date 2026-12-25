package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.CreditAppealService;
import com.huas.seatguard.service.StudentAdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminCreditController {
    private final StudentAdminService studentAdminService;
    private final CreditAppealService appealService;

    public AdminCreditController(StudentAdminService studentAdminService, CreditAppealService appealService) {
        this.studentAdminService = studentAdminService;
        this.appealService = appealService;
    }

    @GetMapping("/students/credit")
    public Dtos.AdminCreditView studentCredit(@RequestParam String username,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return studentAdminService.getCredit(username, page, size);
    }

    @PostMapping("/students/{id}/credit-adjustments")
    public Dtos.AdminCreditView adjust(@PathVariable Long id, @Valid @RequestBody Dtos.CreditAdjustRequest body) {
        return studentAdminService.adjustCredit(AuthContext.current(), id, body.delta(), body.reason());
    }

    @GetMapping("/credit-appeals")
    public List<Dtos.CreditAppealView> appeals(@RequestParam(defaultValue = "ALL") String status) {
        return appealService.listForAdmin(status);
    }

    @PostMapping("/credit-appeals/{id}/resolve")
    public Dtos.CreditAppealView resolve(@PathVariable Long id,
                                         @Valid @RequestBody Dtos.CreditAppealResolveRequest body) {
        return appealService.resolve(AuthContext.current(), id, body.approve(), body.note());
    }

    @GetMapping("/appeal-reviewers")
    public List<Dtos.ReviewerView> reviewers() {
        return appealService.listReviewers();
    }

    @PutMapping("/appeal-reviewers/{userId}")
    public Dtos.ReviewerView setReviewer(@PathVariable Long userId,
                                         @Valid @RequestBody Dtos.ReviewerAssignmentRequest body) {
        return appealService.setReviewer(AuthContext.current(), userId, body.reviewer());
    }
}
