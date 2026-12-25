package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.Role;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地模拟的“学校统一身份认证”。
 * 密码和连续失败锁定状态只属于这个外部认证替身，不写入本系统的业务表。
 */
@Service
public class MockIdentityProvider {
    private record Account(String password, String name, Role role) {}
    private static final class State {
        int failures;
        Instant lockedUntil;
    }

    private static final Map<String, Account> ACCOUNTS = Map.of(
            "admin", new Account("Admin@123", "图书馆管理员", Role.ADMIN),
            "staff01", new Account("Admin@123", "张老师", Role.ADMIN),
            "202514060320", new Account("Student@123", "别海月", Role.STUDENT),
            "202514060321", new Account("Student@123", "李同学", Role.STUDENT),
            "202514060322", new Account("Student@123", "王同学", Role.STUDENT),
            "202514060323", new Account("Student@123", "赵同学", Role.STUDENT)
    );

    private final Map<String, State> states = new ConcurrentHashMap<>();
    private final Clock clock;

    public MockIdentityProvider(Clock clock) {
        this.clock = clock;
    }

    public synchronized AuthPrincipal authenticate(String rawUsername, String password) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        Instant now = Instant.now(clock);
        State state = states.computeIfAbsent(username, k -> new State());
        if (state.lockedUntil != null) {
            if (now.isBefore(state.lockedUntil)) {
                long seconds = Duration.between(now, state.lockedUntil).toSeconds();
                throw new ApiException(HttpStatus.LOCKED,
                        "连续密码错误次数过多，认证已锁定，请约 " + Math.max(1, (seconds + 59) / 60) + " 分钟后再试");
            }
            state.lockedUntil = null;
            state.failures = 0;
        }
        Account account = ACCOUNTS.get(username);
        if (account == null || !account.password().equals(password)) {
            state.failures++;
            if (state.failures >= 3) {
                state.failures = 0;
                state.lockedUntil = now.plusSeconds(300);
                throw new ApiException(HttpStatus.LOCKED, "连续 3 次密码错误，认证已锁定 5 分钟");
            }
            throw ApiException.unauthorized("账号或密码错误，已连续失败 " + state.failures + " 次；连续 3 次将锁定 5 分钟");
        }
        states.remove(username);
        return new AuthPrincipal(null, username, account.name(), account.role());
    }
}
