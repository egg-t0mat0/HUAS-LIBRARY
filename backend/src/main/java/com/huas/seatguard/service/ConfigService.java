package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.ConfigItem;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.ConfigItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ConfigService {
    public static final String CHECKIN_WINDOW = "checkinWindowMinutes";
    public static final String TEMP_LEAVE_MINUTES = "tempLeaveMinutes";
    public static final String MAX_TEMP_LEAVE_COUNT = "maxTempLeaveCount";
    public static final String INITIAL_CREDIT = "initialCredit";
    public static final String NO_SHOW_DEDUCTION = "noShowDeduction";
    public static final String LOW_CREDIT_THRESHOLD = "lowCreditThreshold";
    public static final String MONTHLY_RECOVERY = "monthlyRecovery";
    public static final String MAX_CREDIT = "maxCredit";

    private static final Map<String, String[]> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put(CHECKIN_WINDOW, new String[]{"15", "预约开始后允许签到的时间窗（分钟，含两端）"});
        DEFAULTS.put(TEMP_LEAVE_MINUTES, new String[]{"15", "暂时离开后保留座位的时间（分钟）"});
        DEFAULTS.put(MAX_TEMP_LEAVE_COUNT, new String[]{"2", "一次预约内最多可暂时离开的次数"});
        DEFAULTS.put(INITIAL_CREDIT, new String[]{"100", "新学生的初始信用分"});
        DEFAULTS.put(NO_SHOW_DEDUCTION, new String[]{"5", "超时未签到（爽约）扣除的信用分"});
        DEFAULTS.put(LOW_CREDIT_THRESHOLD, new String[]{"60", "低于该分数时不能预约热门时段"});
        DEFAULTS.put(MONTHLY_RECOVERY, new String[]{"5", "每月 1 日恢复的信用分"});
        DEFAULTS.put(MAX_CREDIT, new String[]{"100", "信用分上限"});
    }

    public record RuleSnapshot(int checkinWindowMinutes, int tempLeaveMinutes, int maxTempLeaveCount,
                               int initialCredit, int noShowDeduction, int lowCreditThreshold,
                               int monthlyRecovery, int maxCredit) {}

    private final ConfigItemRepository repository;
    private final AuditService auditService;
    private final Clock clock;

    public ConfigService(ConfigItemRepository repository, AuditService auditService, Clock clock) {
        this.repository = repository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public void ensureDefaults() {
        LocalDateTime now = LocalDateTime.now(clock);
        DEFAULTS.forEach((key, value) -> {
            if (repository.findById(key).isEmpty()) {
                ConfigItem item = new ConfigItem();
                item.setConfigKey(key);
                item.setConfigValue(value[0]);
                item.setDescription(value[1]);
                item.setUpdatedAt(now);
                repository.save(item);
            }
        });
    }

    @Transactional(readOnly = true)
    public int getInt(String key) {
        ConfigItem item = repository.findById(key)
                .orElseThrow(() -> new IllegalStateException("缺少系统配置：" + key));
        try {
            return Integer.parseInt(item.getConfigValue().trim());
        } catch (NumberFormatException e) {
            throw new IllegalStateException("配置 " + key + " 不是整数");
        }
    }

    @Transactional(readOnly = true)
    public RuleSnapshot snapshot() {
        return new RuleSnapshot(getInt(CHECKIN_WINDOW), getInt(TEMP_LEAVE_MINUTES),
                getInt(MAX_TEMP_LEAVE_COUNT), getInt(INITIAL_CREDIT), getInt(NO_SHOW_DEDUCTION),
                getInt(LOW_CREDIT_THRESHOLD), getInt(MONTHLY_RECOVERY), getInt(MAX_CREDIT));
    }

    @Transactional(readOnly = true)
    public List<Dtos.ConfigView> list() {
        return repository.findAll().stream()
                .sorted((a, b) -> a.getConfigKey().compareTo(b.getConfigKey()))
                .map(i -> new Dtos.ConfigView(i.getConfigKey(), i.getConfigValue(), i.getDescription(), i.getUpdatedAt()))
                .toList();
    }

    private void validateValue(String key, int v) {
        switch (key) {
            case CHECKIN_WINDOW -> { if (v < 1 || v > 120) throw ApiException.badRequest("签到时限应在 1–120 分钟之间"); }
            case TEMP_LEAVE_MINUTES -> { if (v < 1 || v > 240) throw ApiException.badRequest("暂离时长应在 1–240 分钟之间"); }
            case MAX_TEMP_LEAVE_COUNT -> { if (v < 0 || v > 20) throw ApiException.badRequest("暂离次数上限应在 0–20 之间"); }
            case INITIAL_CREDIT, LOW_CREDIT_THRESHOLD, MONTHLY_RECOVERY, NO_SHOW_DEDUCTION ->
                    { if (v < 0 || v > 100) throw ApiException.badRequest("信用分相关配置应在 0–100 之间"); }
            case MAX_CREDIT -> { if (v < 1 || v > 100) throw ApiException.badRequest("信用分上限应在 1–100 之间"); }
            default -> throw ApiException.badRequest("不支持修改的配置项：" + key);
        }
    }

    @Transactional
    public List<Dtos.ConfigView> update(Map<String, String> values, AuthPrincipal admin) {
        if (values == null || values.isEmpty()) {
            throw ApiException.badRequest("配置不能为空");
        }
        Map<String, Integer> next = new LinkedHashMap<>();
        for (String key : DEFAULTS.keySet()) {
            next.put(key, getInt(key));
        }
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (!DEFAULTS.containsKey(e.getKey())) {
                throw ApiException.badRequest("不支持修改的配置项：" + e.getKey());
            }
            int v;
            try {
                v = Integer.parseInt(e.getValue() == null ? "" : e.getValue().trim());
            } catch (NumberFormatException ex) {
                throw ApiException.badRequest("配置 " + e.getKey() + " 必须是整数");
            }
            validateValue(e.getKey(), v);
            next.put(e.getKey(), v);
        }
        if (next.get(LOW_CREDIT_THRESHOLD) > next.get(MAX_CREDIT)) {
            throw ApiException.badRequest("低信用分门槛不能高于信用分上限");
        }
        if (next.get(INITIAL_CREDIT) > next.get(MAX_CREDIT)) {
            throw ApiException.badRequest("初始信用分不能高于信用分上限");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (Map.Entry<String, String> e : values.entrySet()) {
            ConfigItem item = repository.findById(e.getKey()).orElseThrow();
            String newValue = String.valueOf(next.get(e.getKey()));
            item.setConfigValue(newValue);
            item.setUpdatedAt(now);
            repository.save(item);
        }
        auditService.log(admin, "CONFIG_UPDATE", null, null, null, null,
                "更新业务参数：" + String.join(", ", values.keySet()), now);
        return list();
    }
}
