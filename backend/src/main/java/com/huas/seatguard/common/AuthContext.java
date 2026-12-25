package com.huas.seatguard.common;

import com.huas.seatguard.domain.Role;

public final class AuthContext {
    private static final ThreadLocal<AuthPrincipal> CURRENT = new ThreadLocal<>();

    private AuthContext() {}

    public static void set(AuthPrincipal principal) {
        CURRENT.set(principal);
    }

    public static AuthPrincipal current() {
        AuthPrincipal p = CURRENT.get();
        if (p == null) {
            throw ApiException.unauthorized("请先登录");
        }
        return p;
    }

    public static AuthPrincipal requireStudent() {
        AuthPrincipal p = current();
        if (p.role() != Role.STUDENT) {
            throw ApiException.forbidden("仅学生账号可以执行此操作");
        }
        return p;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
