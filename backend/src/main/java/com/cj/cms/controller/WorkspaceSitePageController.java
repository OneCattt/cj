package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CreateSitePageRequest;
import com.cj.cms.dto.PublishPageResponse;
import com.cj.cms.dto.SitePageDraftResponse;
import com.cj.cms.dto.UpdatePagePathRequest;
import com.cj.cms.dto.UpdateSitePageDraftRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SitePagePublishService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台：站点页面新建、路径管理、草稿读写与手动发布接口（Issues #4、#23–#27）。
 * 所有接口受 {@code /api/workspace/**} 鉴权保护，匿名访客与跨工作空间账号无法读取草稿。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}/pages")
public class WorkspaceSitePageController {

    private final SitePagePublishService sitePagePublishService;

    public WorkspaceSitePageController(SitePagePublishService sitePagePublishService) {
        this.sitePagePublishService = sitePagePublishService;
    }

    /**
     * 在指定站点下新建自定义页面（默认处于草稿态）。
     */
    @PostMapping
    public ApiResponse<SitePageDraftResponse> createPage(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateSitePageRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        SitePageDraftResponse created = sitePagePublishService.createPage(siteId, request, principal);
        return ApiResponse.ok("页面已创建", created);
    }

    /**
     * 读取指定页面的草稿内容与已发布状态。
     */
    @GetMapping("/{pageId}/draft")
    public ApiResponse<SitePageDraftResponse> getDraft(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(sitePagePublishService.getPageDraft(siteId, pageId, principal));
    }

    /**
     * 保存页面草稿，不改变访客线上可见的已发布内容；支持草稿版本乐观锁校验。
     */
    @PutMapping("/{pageId}/draft")
    public ApiResponse<SitePageDraftResponse> updateDraft(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody UpdateSitePageDraftRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        SitePageDraftResponse updated = sitePagePublishService.updatePageDraft(siteId, pageId, request, principal);
        return ApiResponse.ok("草稿已保存", updated);
    }

    /**
     * 修改非首页页面的访问路径（校验同站点唯一性及不与重定向冲突）。
     */
    @PatchMapping("/{pageId}/path")
    public ApiResponse<SitePageDraftResponse> updatePagePath(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody UpdatePagePathRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        SitePageDraftResponse updated = sitePagePublishService.updatePagePath(siteId, pageId, request.getPath(), principal);
        return ApiResponse.ok("页面路径已更新", updated);
    }

    /**
     * 逻辑删除非首页页面。
     */
    @DeleteMapping("/{pageId}")
    public ApiResponse<Void> deletePage(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        sitePagePublishService.deletePage(siteId, pageId, principal);
        return ApiResponse.ok("页面已删除", null);
    }

    /**
     * 手动发布指定页面，生成新版本快照并更新线上公开版本。
     */
    @PostMapping("/{pageId}/publish")
    public ApiResponse<PublishPageResponse> publishPage(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        PublishPageResponse published = sitePagePublishService.publishPage(siteId, pageId, principal);
        return ApiResponse.ok("页面发布成功", published);
    }
}
