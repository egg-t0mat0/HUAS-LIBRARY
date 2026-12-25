package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.HotPeriod;
import com.huas.seatguard.domain.ReadingArea;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.domain.SeatTypes;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.HotPeriodRepository;
import com.huas.seatguard.repository.ReadingAreaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class HotPeriodService {
    private final HotPeriodRepository repository;
    private final ReadingAreaRepository areaRepository;
    private final AuditService auditService;
    private final Clock clock;

    public HotPeriodService(HotPeriodRepository repository, ReadingAreaRepository areaRepository,
                            AuditService auditService, Clock clock) {
        this.repository = repository;
        this.areaRepository = areaRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Dtos.HotPeriodView> list() {
        return repository.findAllByOrderByIdAsc().stream().map(this::view).toList();
    }

    @Transactional
    public Dtos.HotPeriodView create(Dtos.HotPeriodRequest req, AuthPrincipal admin) {
        HotPeriod p = new HotPeriod();
        apply(p, req);
        p.setCreatedAt(LocalDateTime.now(clock));
        repository.save(p);
        auditService.log(admin, "HOT_PERIOD_CREATE", null, null, null,
                "新增热门时段：" + p.getName(), "时段 " + p.getStartTime() + " - " + p.getEndTime());
        return view(p);
    }

    @Transactional
    public Dtos.HotPeriodView update(Long id, Dtos.HotPeriodRequest req, AuthPrincipal admin) {
        HotPeriod p = repository.findById(id).orElseThrow(() -> ApiException.notFound("热门时段不存在"));
        apply(p, req);
        repository.save(p);
        auditService.log(admin, "HOT_PERIOD_UPDATE", null, null, null,
                "修改热门时段：" + p.getName(), "时段 " + p.getStartTime() + " - " + p.getEndTime());
        return view(p);
    }

    @Transactional
    public void delete(Long id, AuthPrincipal admin) {
        HotPeriod p = repository.findById(id).orElseThrow(() -> ApiException.notFound("热门时段不存在"));
        auditService.log(admin, "HOT_PERIOD_DELETE", null, null, null,
                "删除热门时段：" + p.getName(), null);
        repository.delete(p);
    }

    private void apply(HotPeriod p, Dtos.HotPeriodRequest req) {
        if (req.startTime() == null || req.endTime() == null || !req.startTime().isBefore(req.endTime())) {
            throw ApiException.badRequest("热门时段的开始时间必须早于结束时间");
        }
        if (req.daysOfWeek() == null || req.daysOfWeek().isEmpty()
                || req.daysOfWeek().stream().anyMatch(d -> d == null || d < 1 || d > 7)) {
            throw ApiException.badRequest("生效星期必须是 1（周一）到 7（周日）");
        }
        ReadingArea area = null;
        if (req.areaId() != null) {
            area = areaRepository.findById(req.areaId()).orElseThrow(() -> ApiException.badRequest("阅览区不存在"));
        }
        String seatType = req.seatType() == null ? null : req.seatType().trim();
        if (seatType != null && seatType.isEmpty()) {
            seatType = null;
        }
        if (seatType != null && !SeatTypes.ALL.contains(seatType)) {
            throw ApiException.badRequest("座位类型只能是：靠窗、带电源、普通，或留空表示全部");
        }
        p.setName(req.name().trim());
        p.setArea(area);
        p.setSeatType(seatType);
        p.setStartTime(req.startTime());
        p.setEndTime(req.endTime());
        p.setDaysOfWeek(req.daysOfWeek().stream().distinct().sorted().map(String::valueOf).collect(Collectors.joining(",")));
        p.setEnabled(req.enabled() == null || req.enabled());
    }

    @Transactional(readOnly = true)
    public boolean isHot(Seat seat, LocalDate date, LocalTime start, LocalTime end) {
        int day = date.getDayOfWeek().getValue();
        for (HotPeriod p : repository.findAllByOrderByIdAsc()) {
            if (!p.isEnabled()) {
                continue;
            }
            if (p.getArea() != null && !p.getArea().getId().equals(seat.getArea().getId())) {
                continue;
            }
            if (p.getSeatType() != null && !p.getSeatType().equals(seat.getSeatType())) {
                continue;
            }
            List<Integer> days = parseDays(p.getDaysOfWeek());
            if (!days.contains(day)) {
                continue;
            }
            if (p.getStartTime().isBefore(end) && p.getEndTime().isAfter(start)) {
                return true;
            }
        }
        return false;
    }

    private Dtos.HotPeriodView view(HotPeriod p) {
        return new Dtos.HotPeriodView(p.getId(), p.getName(),
                p.getArea() == null ? null : p.getArea().getId(),
                p.getArea() == null ? null : p.getArea().getName(),
                p.getSeatType(), p.getStartTime(), p.getEndTime(), parseDays(p.getDaysOfWeek()),
                p.isEnabled(), p.getCreatedAt());
    }

    private List<Integer> parseDays(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .map(Integer::valueOf).sorted(Comparator.naturalOrder()).toList();
    }
}
