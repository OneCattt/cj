package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.AuditLogPageResponse;
import com.cj.cms.dto.EnterpriseOnboardingResponse;
import com.cj.cms.dto.ExpiryScanResultResponse;
import com.cj.cms.dto.ImpersonationSessionResponse;
import com.cj.cms.dto.ManualSuspendRequest;
import com.cj.cms.dto.PlatformBrandResponse;
import com.cj.cms.dto.PlatformSiteItemResponse;
import com.cj.cms.dto.RenewSiteRequest;
import com.cj.cms.dto.SiteRenewalRecordResponse;
import com.cj.cms.dto.StartImpersonationRequest;
import com.cj.cms.dto.UpdateAccountStatusRequest;
import com.cj.cms.dto.UpdatePlatformBrandRequest;
import com.cj.cms.dto.UpdateWorkspaceQuotasRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.BrandSettingsService;
import com.cj.cms.service.PlatformGovernanceService;
import com.cj.cms.service.SiteLifecycleService;
import com.cj.cms.service.SystemAuditLogService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 平台管理后台：资源额度分配、全平台站点归属、企业账号启停、操作审计日志与有审计代运营接口（Issues #8、#9、#10）。
 */
@RestController
@RequestMapping("/api/platform")
public class PlatformGovernanceController {

    private final PlatformGovernanceService governanceService;
    private final SiteLifecycleService siteLifecycleService;
    private final BrandSettingsService brandSettingsService;
    private final SystemAuditLogService auditLogService;

    public PlatformGovernanceController(
            PlatformGovernanceService governanceService,
            SiteLifecycleService siteLifecycleService,
            BrandSettingsService brandSettingsService,
            SystemAuditLogService auditLogService
    ) {
        this.governanceService = governanceService;
        this.siteLifecycleService = siteLifecycleService;
        this.brandSettingsService = brandSettingsService;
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

    /**
     * 平台管理员手工停服指定站点（Issue #11 · Q23、ADR-0004）。
     */
    @PostMapping("/sites/{siteId}/suspend")
    public ApiResponse<PlatformSiteItemResponse> suspendSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        String reason = request == null ? "平台手工停服" : request.getReason();
        return ApiResponse.ok("站点已手工停服", siteLifecycleService.setManualSuspended(siteId, true, reason, operator));
    }

    /**
     * 平台管理员解除手工停服（若存在到期停服或回收站状态则仍保留限制，Issue #11 · ADR-0004）。
     */
    @PostMapping("/sites/{siteId}/resume")
    public ApiResponse<PlatformSiteItemResponse> resumeSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        String reason = request == null ? "平台解除手工停服" : request.getReason();
        return ApiResponse.ok("已解除手工停服", siteLifecycleService.setManualSuspended(siteId, false, reason, operator));
    }

    /**
     * 将站点逻辑删除移入回收站（立即停止公开访问，保留全部历史数据，Issue #11 · Q28）。
     */
    @PostMapping("/sites/{siteId}/recycle")
    public ApiResponse<PlatformSiteItemResponse> recycleSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        String reason = request == null ? "平台移入回收站" : request.getReason();
        return ApiResponse.ok("站点已移入回收站", siteLifecycleService.moveToRecycleBin(siteId, reason, operator));
    }

    /**
     * 从回收站恢复站点（不解除手工停服与到期限制，Issue #11 · Q28、ADR-0004）。
     */
    @PostMapping("/sites/{siteId}/restore")
    public ApiResponse<PlatformSiteItemResponse> restoreSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        String reason = request == null ? "平台从回收站恢复" : request.getReason();
        return ApiResponse.ok("站点已从回收站恢复", siteLifecycleService.restoreFromRecycleBin(siteId, reason, operator));
    }

    /**
     * 手动按月/按年续期站点并记录流水，幂等防重（Issue #12 · Q29、Q56）。
     */
    @PostMapping("/sites/{siteId}/renew")
    public ApiResponse<SiteRenewalRecordResponse> renewSite(
            @PathVariable Long siteId,
            @Valid @RequestBody RenewSiteRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        SiteRenewalRecordResponse res = siteLifecycleService.renewSite(siteId, request, operator);
        String msg = res.isNewlyCreated() ? "站点续期成功" : "该续期请求已处理，未重复延长";
        return ApiResponse.ok(msg, res);
    }

    /**
     * 查看指定站点的续期流水记录。
     */
    @GetMapping("/sites/{siteId}/renewals")
    public ApiResponse<List<SiteRenewalRecordResponse>> listSiteRenewals(@PathVariable Long siteId) {
        return ApiResponse.ok(siteLifecycleService.listRenewalRecords(siteId));
    }

    /**
     * 手动触发一次全平台站点到期提醒与宽限期停服巡检（Issue #12 · Q29）。
     */
    @PostMapping("/sites/expiry-scan")
    public ApiResponse<ExpiryScanResultResponse> runExpiryScan(@AuthenticationPrincipal AuthPrincipal operator) {
        return ApiResponse.ok("到期巡检执行完成", siteLifecycleService.runExpiryCheckAt(LocalDateTime.now(ZoneOffset.UTC), operator));
    }

    /**
     * 获取平台品牌配置（Issue #13 · Q52）。
     */
    @GetMapping("/brand")
    public ApiResponse<PlatformBrandResponse> getPlatformBrand() {
        return ApiResponse.ok(brandSettingsService.getPlatformBrand());
    }

    /**
     * 更新平台品牌配置（仅更新平台名称/Logo/版权/域名，不影响客户独立站，Issue #13 · Q52）。
     */
    @PutMapping("/brand")
    public ApiResponse<PlatformBrandResponse> updatePlatformBrand(
            @Valid @RequestBody UpdatePlatformBrandRequest request,
            @AuthenticationPrincipal AuthPrincipal operator
    ) {
        return ApiResponse.ok("平台品牌配置已保存", brandSettingsService.updatePlatformBrand(request, operator));
    }
}
