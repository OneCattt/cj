package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ImpersonationSessionResponse;
import com.cj.cms.dto.WorkspaceDashboardResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.EnterpriseOnboardingService;
import com.cj.cms.service.PlatformGovernanceService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台概览与代运营退出接口，仅返回当前已认证主体所属独立工作空间的数据。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceDashboardController {

    private final EnterpriseOnboardingService onboardingService;
    private final PlatformGovernanceService platformGovernanceService;

    public WorkspaceDashboardController(
            EnterpriseOnboardingService onboardingService,
            PlatformGovernanceService platformGovernanceService
    ) {
        this.onboardingService = onboardingService;
        this.platformGovernanceService = platformGovernanceService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<WorkspaceDashboardResponse> dashboard(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(onboardingService.getWorkspaceDashboard(principal));
    }

    /**
     * 结束当前代运营会话并立即作废令牌（Issue #10 · Q24）。
     */
    @PostMapping("/impersonation/end")
    public ApiResponse<ImpersonationSessionResponse> endCurrentImpersonation(
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        if (principal == null || !principal.isImpersonating()) {
            throw BusinessException.badRequest("当前不是代运营会话");
        }
        return ApiResponse.ok(
                "已退出代运营会话",
                platformGovernanceService.endImpersonation(principal.impersonationSessionId(), principal)
        );
    }
}
