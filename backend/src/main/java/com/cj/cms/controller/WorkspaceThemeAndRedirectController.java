package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CopySiteThemeRequest;
import com.cj.cms.dto.CopySiteThemeResponse;
import com.cj.cms.dto.CreateSiteRedirectRequest;
import com.cj.cms.dto.SaveThemePresetRequest;
import com.cj.cms.dto.SiteRedirectResponse;
import com.cj.cms.dto.SiteThemePresetResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteThemeAndRedirectService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：站点主题预设与路径重定向管理接口（Issues #26、#27）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceThemeAndRedirectController {

    private final SiteThemeAndRedirectService themeAndRedirectService;

    public WorkspaceThemeAndRedirectController(SiteThemeAndRedirectService themeAndRedirectService) {
        this.themeAndRedirectService = themeAndRedirectService;
    }

    /**
     * 查询当前站点的主题预设列表。
     */
    @GetMapping("/themes")
    public ApiResponse<List<SiteThemePresetResponse>> listThemePresets(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(themeAndRedirectService.listThemePresets(siteId, principal));
    }

    /**
     * 新建主题预设（仅保存，不立即启用，不影响访客）。
     */
    @PostMapping("/themes")
    public ApiResponse<SiteThemePresetResponse> createThemePreset(
            @PathVariable Long siteId,
            @Valid @RequestBody SaveThemePresetRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("主题预设已保存", themeAndRedirectService.createThemePreset(siteId, request, principal));
    }

    /**
     * 修改主题预设配置（未启用预设不影响访客）。
     */
    @PutMapping("/themes/{presetId}")
    public ApiResponse<SiteThemePresetResponse> updateThemePreset(
            @PathVariable Long siteId,
            @PathVariable Long presetId,
            @Valid @RequestBody SaveThemePresetRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("主题预设已更新", themeAndRedirectService.updateThemePreset(siteId, presetId, request, principal));
    }

    /**
     * 启用指定主题预设，使站点下所有关联页面一致应用该主题，且保留所有页面草稿。
     */
    @PostMapping("/themes/{presetId}/activate")
    public ApiResponse<SiteThemePresetResponse> activateThemePreset(
            @PathVariable Long siteId,
            @PathVariable Long presetId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("主题已启用", themeAndRedirectService.activateThemePreset(siteId, presetId, principal));
    }

    /**
     * 从同工作空间另一站点跨站复制主题样式与授权素材（Issue #33）。
     */
    @PostMapping("/themes/copy-from")
    public ApiResponse<CopySiteThemeResponse> copyThemeFromSite(
            @PathVariable Long siteId,
            @Valid @RequestBody CopySiteThemeRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("跨站主题复制成功", themeAndRedirectService.copyThemeFromSite(siteId, request, principal));
    }

    /**
     * 查询当前站点的 301/302 路径重定向规则列表。
     */
    @GetMapping("/redirects")
    public ApiResponse<List<SiteRedirectResponse>> listRedirects(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(themeAndRedirectService.listRedirects(siteId, principal));
    }

    /**
     * 新增 301/302 重定向规则。
     */
    @PostMapping("/redirects")
    public ApiResponse<SiteRedirectResponse> createRedirect(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateSiteRedirectRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("重定向规则已创建", themeAndRedirectService.createRedirect(siteId, request, principal));
    }

    /**
     * 逻辑删除指定重定向规则。
     */
    @DeleteMapping("/redirects/{redirectId}")
    public ApiResponse<Void> deleteRedirect(
            @PathVariable Long siteId,
            @PathVariable Long redirectId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        themeAndRedirectService.deleteRedirect(siteId, redirectId, principal);
        return ApiResponse.ok("重定向规则已删除", null);
    }
}
