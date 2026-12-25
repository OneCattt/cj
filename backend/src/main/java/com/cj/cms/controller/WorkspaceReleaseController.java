package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.ContentVersionItemResponse;
import com.cj.cms.dto.ProductReferenceCheckResponse;
import com.cj.cms.dto.PublishWholeSiteRequest;
import com.cj.cms.dto.RollbackVersionRequest;
import com.cj.cms.dto.SafeUnpublishProductRequest;
import com.cj.cms.dto.SitePublishCheckResponse;
import com.cj.cms.dto.SiteReleaseResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteReleaseAndRollbackService;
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
 * 客户工作台：整站发布与依赖检查（#28）、单项与整站回退（#29）、安全下架被引用产品（#30）接口。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceReleaseController {

    private final SiteReleaseAndRollbackService releaseService;

    public WorkspaceReleaseController(SiteReleaseAndRollbackService releaseService) {
        this.releaseService = releaseService;
    }

    /** 整站发布前检查未上线依赖与待发布变更（只读，#28） */
    @GetMapping("/publish-check")
    public ApiResponse<SitePublishCheckResponse> previewPublish(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.previewSitePublish(siteId, principal));
    }

    /** 确认整站联合发布（原子事务，失败整体回滚，#28） */
    @PostMapping("/publish-all")
    public ApiResponse<SiteReleaseResponse> publishWholeSite(
            @PathVariable Long siteId,
            @Valid @RequestBody(required = false) PublishWholeSiteRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("整站发布成功", releaseService.publishWholeSite(siteId, request, principal));
    }

    /** 查询整站历史发布快照列表（#29） */
    @GetMapping("/releases")
    public ApiResponse<List<SiteReleaseResponse>> listReleases(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.listSiteReleases(siteId, principal));
    }

    /** 整站回退至指定整站发布快照（不影响询盘/积分/账号，#29） */
    @PostMapping("/releases/{releaseNo}/rollback")
    public ApiResponse<SiteReleaseResponse> rollbackWholeSite(
            @PathVariable Long siteId,
            @PathVariable int releaseNo,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("整站已回退至版本 #" + releaseNo, releaseService.rollbackWholeSite(siteId, releaseNo, principal));
    }

    /** 查询单页发布历史版本（#29） */
    @GetMapping("/pages/{pageId}/versions")
    public ApiResponse<List<ContentVersionItemResponse>> listPageVersions(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.listPageVersions(siteId, pageId, principal));
    }

    /** 单页回退至历史版本（#29） */
    @PostMapping("/pages/{pageId}/rollback")
    public ApiResponse<ContentVersionItemResponse> rollbackPage(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody RollbackVersionRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("页面已回退至 v" + request.getVersionNo(), releaseService.rollbackPage(siteId, pageId, request, principal));
    }

    /** 查询单个产品发布历史版本（#29） */
    @GetMapping("/products/{productId}/versions")
    public ApiResponse<List<ContentVersionItemResponse>> listProductVersions(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.listProductVersions(siteId, productId, principal));
    }

    /** 单个产品回退至历史版本（历史素材保持可访问，#29） */
    @PostMapping("/products/{productId}/rollback")
    public ApiResponse<ContentVersionItemResponse> rollbackProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @Valid @RequestBody RollbackVersionRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("产品已回退至 v" + request.getVersionNo(), releaseService.rollbackProduct(siteId, productId, request, principal));
    }

    /** 查询单篇文章发布历史版本（#29） */
    @GetMapping("/articles/{articleId}/versions")
    public ApiResponse<List<ContentVersionItemResponse>> listArticleVersions(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.listArticleVersions(siteId, articleId, principal));
    }

    /** 单篇文章回退至历史版本（#29） */
    @PostMapping("/articles/{articleId}/rollback")
    public ApiResponse<ContentVersionItemResponse> rollbackArticle(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @Valid @RequestBody RollbackVersionRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("文章已回退至 v" + request.getVersionNo(), releaseService.rollbackArticle(siteId, articleId, request, principal));
    }

    /** 检查产品在全站页面的引用位置（只读，#30） */
    @GetMapping("/products/{productId}/references")
    public ApiResponse<ProductReferenceCheckResponse> inspectProductReferences(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(releaseService.inspectProductReferences(siteId, productId, principal));
    }

    /** 确认解除全部页面引用并安全下架产品（唯一商品自动移除空区块，失败整体回滚，#30） */
    @PostMapping("/products/{productId}/unpublish")
    public ApiResponse<ProductReferenceCheckResponse> safeUnpublishProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @RequestBody(required = false) SafeUnpublishProductRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("产品已安全下架", releaseService.safeUnpublishProduct(siteId, productId, request, principal));
    }
}
