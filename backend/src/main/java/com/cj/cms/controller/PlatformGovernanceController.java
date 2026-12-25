package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.AuditLogPageResponse;
import com.cj.cms.dto.EnterpriseOnboardingResponse;
import com.cj.cms.dto.ImpersonationSessionResponse;
import com.cj.cms.dto.PlatformSiteItemResponse;
import com.cj.cms.dto.StartImpersonationRequest;
import com.cj.cms.dto.UpdateAccountStatusRequest;
import com.cj.cms.dto.UpdateWorkspaceQuotasRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.PlatformGovernanceService;
import com.cj.cms.service.SystemAuditLogService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台管理后台：资源额度分配、全平台站点归属、企业账号启停、操作审计日志与有审计代运营接口（Issues #8、#9、#10）。
 */
@RestController
@RequestMapping("/api/platform")
public class PlatformGovernanceController {

    private final PlatformGovernanceService governanceService;
    private final SystemAuditLogService auditLogService;

    public PlatformGovernanceController(
            PlatformGovernanceService governanceService,
            SystemAuditLogService auditLogService
    ) {
        this.governanceService = governanceService;
        this.auditLogService = auditLogService;
    }

    /**
     * 调整工作空间资源额度（最大站点数、存储、域名、语言）。
     */
    @PatchMapping("/workspaces/{workspaceId}/quotas")
    public ApiResponse<EnterpriseOnboardingResponse> updateQuotas(
            @PathVariable Long workspaceId,
            @Valid @RequestBody UpdateWorkspaceQuotasRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        return ApiResponse.ok("工作空间额度已更新", governanceService.updateWorkspaceQuotas(workspaceId, request, operator));
    }

    /**
     * 查看全平台站点及其企业/工作空间归属。
     */
    @GetMapping("/sites")
    public ApiResponse<List<PlatformSiteItemResponse>> listPlatformSites(
            @RequestParam(name = "workspaceId", required = false) Long workspaceId
    ) {
        return ApiResponse.ok(governanceService.listPlatformSites(workspaceId));
    }

    /**
     * 启用或停用外贸企业登录账号（不连带停服站点）。
     */
    @PatchMapping("/enterprises/{accountId}/status")
    public ApiResponse<EnterpriseOnboardingResponse> updateAccountStatus(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountStatusRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        EnterpriseOnboardingResponse result = governanceService.updateAccountStatus(accountId, request, operator);
        String msg = "DISABLED".equals(result.getAccountStatus())
                ? "账号已停用（名下站点服务状态保持不变）"
                : "账号已重新启用";
        return ApiResponse.ok(msg, result);
    }

    /**
     * 分页查询系统操作与代运营审计日志。
     */
    @GetMapping("/audit-logs")
    public ApiResponse<AuditLogPageResponse> listAuditLogs(
            @RequestParam(name = "workspaceId", required = false) Long workspaceId,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "operatorUsername", required = false) String operatorUsername,
            @RequestParam(name = "impersonationOnly", required = false) Boolean impersonationOnly,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize
    ) {
        return ApiResponse.ok(
                auditLogService.queryLogs(workspaceId, action, operatorUsername, impersonationOnly, page, pageSize)
        );
    }

    /**
     * 登记原因后发起指定企业的代运营会话，返回短时效代运营令牌。
     */
    @PostMapping("/impersonation/sessions")
    public ApiResponse<ImpersonationSessionResponse> startImpersonation(
            @Valid @RequestBody StartImpersonationRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        return ApiResponse.ok("已进入代运营会话", governanceService.startImpersonation(request, operator));
    }

    /**
     * 结束指定代运营会话。
     */
    @PostMapping("/impersonation/sessions/{sessionId}/end")
    public ApiResponse<ImpersonationSessionResponse> endImpersonation(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        return ApiResponse.ok("已结束代运营会话", governanceService.endImpersonation(sessionId, operator));
    }

    /**
     * 查询平台代运营会话记录。
     */
    @GetMapping("/impersonation/sessions")
    public ApiResponse<List<ImpersonationSessionResponse>> listImpersonationSessions(
            @RequestParam(name = "workspaceId", required = false) Long workspaceId
    ) {
        return ApiResponse.ok(governanceService.listImpersonationSessions(workspaceId));
    }
}
