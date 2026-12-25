package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.PageSharedOverrideResponse;
import com.cj.cms.dto.SaveSharedBlockRequest;
import com.cj.cms.dto.SiteSharedBlockResponse;
import com.cj.cms.dto.UpdatePageSharedOverrideRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteSharedBlockService;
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
 * 客户工作台：全站公共区块（共享页眉/页脚）与单页覆盖策略接口（Issue #31 · Q38）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceSharedBlockController {

    private final SiteSharedBlockService sharedBlockService;

    public WorkspaceSharedBlockController(SiteSharedBlockService sharedBlockService) {
        this.sharedBlockService = sharedBlockService;
    }

    @GetMapping("/shared-blocks")
    public ApiResponse<List<SiteSharedBlockResponse>> listSharedBlocks(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(sharedBlockService.listSharedBlocks(siteId, principal));
    }

    @PutMapping("/shared-blocks/{slotKey}")
    public ApiResponse<SiteSharedBlockResponse> updateDraft(
            @PathVariable Long siteId,
            @PathVariable String slotKey,
            @Valid @RequestBody SaveSharedBlockRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("公共区块草稿已保存", sharedBlockService.updateSharedBlockDraft(siteId, slotKey, request, principal));
    }

    @PostMapping("/shared-blocks/{slotKey}/publish")
    public ApiResponse<SiteSharedBlockResponse> publish(
            @PathVariable Long siteId,
            @PathVariable String slotKey,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("公共区块已发布并同步关联页面", sharedBlockService.publishSharedBlock(siteId, slotKey, principal));
    }

    @GetMapping("/pages/{pageId}/shared-overrides")
    public ApiResponse<List<PageSharedOverrideResponse>> listPageOverrides(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(sharedBlockService.listPageOverrides(siteId, pageId, principal));
    }

    @PutMapping("/pages/{pageId}/shared-overrides/{slotKey}")
    public ApiResponse<PageSharedOverrideResponse> updatePageOverride(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @PathVariable String slotKey,
            @Valid @RequestBody UpdatePageSharedOverrideRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("单页公共区块策略已更新", sharedBlockService.updatePageOverride(siteId, pageId, slotKey, request, principal));
    }
}
