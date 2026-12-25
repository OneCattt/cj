package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CreateSiteRequest;
import com.cj.cms.dto.SiteDetailResponse;
import com.cj.cms.dto.SiteSummaryResponse;
import com.cj.cms.dto.SiteTemplateResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceSiteService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    public WorkspaceSiteController(WorkspaceSiteService workspaceSiteService) {
        this.workspaceSiteService = workspaceSiteService;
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
}
