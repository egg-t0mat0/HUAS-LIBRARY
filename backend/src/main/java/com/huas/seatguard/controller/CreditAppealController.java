package com.huas.seatguard.controller;

import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.service.CreditAppealService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/credit/appeals")
public class CreditAppealController {
    private final CreditAppealService appealService;

    public CreditAppealController(CreditAppealService appealService) {
        this.appealService = appealService;
    }

    @GetMapping
    public List<Dtos.CreditAppealView> mine() {
        return appealService.listMine(AuthContext.requireStudent().userId());
    }

    @PostMapping
    public Dtos.CreditAppealView apply(@Valid @RequestBody Dtos.CreditAppealRequest body) {
        return appealService.apply(AuthContext.requireStudent().userId(), body.creditRecordId(), body.reason());
    }
}
