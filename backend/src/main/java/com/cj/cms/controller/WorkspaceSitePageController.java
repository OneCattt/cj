package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.PublishPageResponse;
import com.cj.cms.dto.SitePageDraftResponse;
import com.cj.cms.dto.UpdateSitePageDraftRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SitePagePublishService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台：站点页面私有草稿读取、保存草稿与手动发布接口（Q6、Q48、Q58）。
 * 所有接口受 {@code /api/workspace/**} 鉴权保护，匿名访客与跨工作空间账号无法读取草稿。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}/pages/{pageId}")
public class WorkspaceSitePageController {

    private final SitePagePublishService sitePagePublishService;

    public WorkspaceSitePageController(SitePagePublishService sitePagePublishService) {
        this.sitePagePublishService = sitePagePublishService;
    }

    /**
     * 读取指定页面的草稿内容与已发布状态。
     */
    @GetMapping("/draft")
    public ApiResponse<SitePageDraftResponse> getDraft(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(sitePagePublishService.getPageDraft(siteId, pageId, principal));
    }

    /**
     * 保存页面草稿，不改变访客线上可见的已发布内容。
     */
    @PutMapping("/draft")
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
     * 手动发布指定页面，生成新版本快照并更新线上公开版本。
     */
    @PostMapping("/publish")
    public ApiResponse<PublishPageResponse> publishPage(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        PublishPageResponse published = sitePagePublishService.publishPage(siteId, pageId, principal);
        return ApiResponse.ok("页面发布成功", published);
    }
}
