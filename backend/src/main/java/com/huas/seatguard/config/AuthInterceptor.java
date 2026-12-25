package com.huas.seatguard.config;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthContext;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final SessionService sessionService;

    public AuthInterceptor(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("请先登录");
        }
        String token = authorization.substring(7).trim();
        AuthPrincipal principal = sessionService.resolve(token);
        if (principal == null) {
            throw ApiException.unauthorized("登录已过期，请重新登录");
        }
        String path = request.getRequestURI();
        if (path.startsWith("/api/admin/") && principal.role() != Role.ADMIN) {
            throw ApiException.forbidden("越权访问：需要管理员权限");
        }
        AuthContext.set(principal);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
