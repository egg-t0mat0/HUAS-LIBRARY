package com.huas.seatguard.service;

import com.huas.seatguard.common.AuthPrincipal;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SessionService {
    private record Session(AuthPrincipal principal, Instant expiresAt) {}

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Clock clock;

    public SessionService(Clock clock) {
        this.clock = clock;
    }

    public String issue(AuthPrincipal principal) {
        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        sessions.put(token, new Session(principal, Instant.now(clock).plus(Duration.ofHours(12))));
        return token;
    }

    public AuthPrincipal resolve(String token) {
        Session s = sessions.get(token);
        if (s == null) {
            return null;
        }
        if (Instant.now(clock).isAfter(s.expiresAt())) {
            sessions.remove(token);
            return null;
        }
        return s.principal();
    }

    public void revoke(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }
}
