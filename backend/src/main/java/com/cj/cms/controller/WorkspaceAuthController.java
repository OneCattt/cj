package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.LoginRequest;
import com.cj.cms.dto.LoginResponse;
import com.cj.cms.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台认证接口（仅支持平台开户后的外贸企业账号登录，不开放自助注册）。
 */
@RestController
@RequestMapping("/api/workspace/auth")
public class WorkspaceAuthController {

    private final AuthService authService;

    public WorkspaceAuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.loginEnterprise(request));
    }
}
