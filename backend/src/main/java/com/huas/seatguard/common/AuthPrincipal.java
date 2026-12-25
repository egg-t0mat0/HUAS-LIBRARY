package com.huas.seatguard.common;

import com.huas.seatguard.domain.Role;

public record AuthPrincipal(Long userId, String username, String name, Role role) {
}
