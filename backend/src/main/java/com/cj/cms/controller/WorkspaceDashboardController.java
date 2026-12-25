package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.WorkspaceDashboardResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.EnterpriseOnboardingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台概览接口，仅返回当前登录外贸企业所属独立工作空间的数据。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceDashboardController {

    private final EnterpriseOnboardingService onboardingService;

    public WorkspaceDashboardController(EnterpriseOnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<WorkspaceDashboardResponse> dashboard(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(onboardingService.getWorkspaceDashboard(principal));
    }
}
