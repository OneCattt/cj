package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CreateEnterpriseRequest;
import com.cj.cms.dto.EnterpriseOnboardingResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.EnterpriseOnboardingService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台管理后台：外贸企业开户与工作空间列表接口。
 */
@RestController
@RequestMapping("/api/platform/enterprises")
public class PlatformEnterpriseController {

    private final EnterpriseOnboardingService onboardingService;

    public PlatformEnterpriseController(EnterpriseOnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @PostMapping
    public ApiResponse<EnterpriseOnboardingResponse> create(
            @Valid @RequestBody CreateEnterpriseRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        EnterpriseOnboardingResponse result = onboardingService.createEnterprise(request, operator);
        String message = result.isNewlyCreated() ? "开户成功，已发放初始 1,000 AI 积分" : "该开户请求已处理，未重复发放积分";
        return ApiResponse.ok(message, result);
    }

    @GetMapping
    public ApiResponse<List<EnterpriseOnboardingResponse>> list() {
        return ApiResponse.ok(onboardingService.listEnterprises());
    }
}
