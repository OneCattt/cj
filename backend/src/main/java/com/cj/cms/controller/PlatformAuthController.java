package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.LoginRequest;
import com.cj.cms.dto.LoginResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台管理后台认证接口。
 */
@RestController
@RequestMapping("/api/platform/auth")
public class PlatformAuthController {

    private final AuthService authService;

    public PlatformAuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.loginPlatformAdmin(request));
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(Map.of(
                "userId", String.valueOf(principal.userId()),
                "username", principal.username(),
                "displayName", principal.displayName(),
                "role", principal.role()
        ));
    }
}
