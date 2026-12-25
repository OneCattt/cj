package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CreateSiteRequest;
import com.cj.cms.dto.ManualSuspendRequest;
import com.cj.cms.dto.PlatformSiteItemResponse;
import com.cj.cms.dto.SiteBrandSettingsResponse;
import com.cj.cms.dto.SiteDetailResponse;
import com.cj.cms.dto.SiteSummaryResponse;
import com.cj.cms.dto.SiteTemplateResponse;
import com.cj.cms.dto.UpdateSiteBrandRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.BrandSettingsService;
import com.cj.cms.service.SiteLifecycleService;
import com.cj.cms.service.WorkspaceSiteService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：建站模板查询、默认模板开站与站点切换管理接口。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceSiteController {

    private final WorkspaceSiteService workspaceSiteService;
    private final SiteLifecycleService siteLifecycleService;
    private final BrandSettingsService brandSettingsService;

    public WorkspaceSiteController(
            WorkspaceSiteService workspaceSiteService,
            SiteLifecycleService siteLifecycleService,
            BrandSettingsService brandSettingsService
    ) {
        this.workspaceSiteService = workspaceSiteService;
        this.siteLifecycleService = siteLifecycleService;
        this.brandSettingsService = brandSettingsService;
    }

    @GetMapping("/templates")
    public ApiResponse<List<SiteTemplateResponse>> listTemplates() {
        return ApiResponse.ok(workspaceSiteService.listTemplates());
    }

    @GetMapping("/sites")
    public ApiResponse<List<SiteSummaryResponse>> listSites(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(workspaceSiteService.listSites(principal.workspaceId()));
    }

    @PostMapping("/sites")
    public ApiResponse<SiteSummaryResponse> createSite(
            @Valid @RequestBody CreateSiteRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        SiteSummaryResponse result = workspaceSiteService.createSite(request, principal);
        String message = result.isNewlyCreated() ? "站点创建成功" : "该建站请求已处理";
        return ApiResponse.ok(message, result);
    }

    @GetMapping("/sites/{siteId}")
    public ApiResponse<SiteDetailResponse> getSiteDetail(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceSiteService.getSiteDetail(siteId, principal));
    }

    /**
     * 查看当前工作空间回收站中的站点列表（Issue #11 · Q28）。
     */
    @GetMapping("/sites/recycle-bin")
    public ApiResponse<List<SiteSummaryResponse>> listRecycledSites(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(workspaceSiteService.listRecycledSites(principal.workspaceId()));
    }

    /**
     * 将本工作空间站点移入回收站（立即停访、保留历史数据，Issue #11 · Q28）。
     */
    @PostMapping("/sites/{siteId}/recycle")
    public ApiResponse<PlatformSiteItemResponse> recycleSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        String reason = request == null ? "工作台移入回收站" : request.getReason();
        return ApiResponse.ok("站点已移入回收站", siteLifecycleService.moveToRecycleBin(siteId, reason, principal));
    }

    /**
     * 从回收站恢复本工作空间站点（保留手工停服与到期限制，Issue #11 · ADR-0004）。
     */
    @PostMapping("/sites/{siteId}/restore")
    public ApiResponse<PlatformSiteItemResponse> restoreSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) ManualSuspendRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        String reason = request == null ? "工作台从回收站恢复" : request.getReason();
        return ApiResponse.ok("站点已恢复", siteLifecycleService.restoreFromRecycleBin(siteId, reason, principal));
    }

    /**
     * 读取站点独立品牌与联系方式配置（Issue #13 · Q52、Q59）。
     */
    @GetMapping("/sites/{siteId}/brand")
    public ApiResponse<SiteBrandSettingsResponse> getSiteBrand(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(brandSettingsService.getSiteBrand(siteId, principal));
    }

    /**
     * 保存站点独立品牌与联系方式草稿（不影响线上，Issue #13）。
     */
    @PutMapping("/sites/{siteId}/brand")
    public ApiResponse<SiteBrandSettingsResponse> updateSiteBrand(
            @PathVariable Long siteId,
            @Valid @RequestBody UpdateSiteBrandRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("站点品牌草稿已保存", brandSettingsService.updateSiteBrandDraft(siteId, request, principal));
    }

    /**
     * 发布站点独立品牌与联系方式到访客端（Issue #13）。
     */
    @PostMapping("/sites/{siteId}/brand/publish")
    public ApiResponse<SiteBrandSettingsResponse> publishSiteBrand(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("站点品牌已发布上线", brandSettingsService.publishSiteBrand(siteId, principal));
    }
}
