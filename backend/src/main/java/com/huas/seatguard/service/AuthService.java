package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.common.AuthPrincipal;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final MockIdentityProvider identityProvider;
    private final SessionService sessionService;
    private final UserRepository userRepository;

    public AuthService(MockIdentityProvider identityProvider, SessionService sessionService,
                       UserRepository userRepository) {
        this.identityProvider = identityProvider;
        this.sessionService = sessionService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Dtos.LoginResponse login(String username, String password) {
        AuthPrincipal auth = identityProvider.authenticate(username, password);
        User user = userRepository.findByUsername(auth.username())
                .orElseThrow(() -> ApiException.unauthorized("认证已通过，但本系统没有对应的演示用户"));
        AuthPrincipal principal = new AuthPrincipal(user.getId(), user.getUsername(), user.getName(), user.getRole());
        String token = sessionService.issue(principal);
        return new Dtos.LoginResponse(token, toView(user));
    }

    public Dtos.UserView me(AuthPrincipal principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> ApiException.unauthorized("账号不存在"));
        return toView(user);
    }

    public void logout(String token) {
        sessionService.revoke(token);
    }

    private Dtos.UserView toView(User u) {
        return new Dtos.UserView(u.getId(), u.getUsername(), u.getName(), u.getRole().name(), u.getCreditScore());
    }
}
