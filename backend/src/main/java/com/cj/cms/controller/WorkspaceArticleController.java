package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.ArticleDetailResponse;
import com.cj.cms.dto.ArticleSummaryResponse;
import com.cj.cms.dto.CreateProductCategoryRequest;
import com.cj.cms.dto.ProductCategoryResponse;
import com.cj.cms.dto.PublishArticleResponse;
import com.cj.cms.dto.SaveArticleDraftRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceArticleService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：站点文章分类维护、文章草稿编辑与独立发布接口（Issue #22 · Q11、Q42）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceArticleController {

    private final WorkspaceArticleService articleService;

    public WorkspaceArticleController(WorkspaceArticleService articleService) {
        this.articleService = articleService;
    }

    /**
     * 查询文章分类列表。
     */
    @GetMapping("/article-categories")
    public ApiResponse<List<ProductCategoryResponse>> listCategories(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(articleService.listCategories(siteId, principal));
    }

    /**
     * 新增文章分类。
     */
    @PostMapping("/article-categories")
    public ApiResponse<ProductCategoryResponse> createCategory(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateProductCategoryRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("文章分类已保存", articleService.createCategory(siteId, request, principal));
    }

    /**
     * 查询文章草稿列表。
     */
    @GetMapping("/articles")
    public ApiResponse<List<ArticleSummaryResponse>> listArticles(
            @PathVariable Long siteId,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "keyword", required = false) String keyword,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(articleService.listArticles(siteId, category, keyword, principal));
    }

    /**
     * 新建文章草稿。
     */
    @PostMapping("/articles")
    public ApiResponse<ArticleDetailResponse> createArticle(
            @PathVariable Long siteId,
            @Valid @RequestBody SaveArticleDraftRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        ArticleDetailResponse created = articleService.createArticleDraft(siteId, request, principal);
        return ApiResponse.ok(created.isNewlyCreated() ? "文章草稿已保存" : "该文章创建请求已处理", created);
    }

    /**
     * 查看单篇文章草稿详情。
     */
    @GetMapping("/articles/{articleId}")
    public ApiResponse<ArticleDetailResponse> getArticle(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(articleService.getArticleDetail(siteId, articleId, principal));
    }

    /**
     * 更新文章草稿（不影响线上已发布文章）。
     */
    @PutMapping("/articles/{articleId}")
    public ApiResponse<ArticleDetailResponse> updateArticle(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @Valid @RequestBody SaveArticleDraftRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("文章草稿已保存", articleService.updateArticleDraft(siteId, articleId, request, principal));
    }

    /**
     * 独立发布单篇文章（不影响首页草稿或其他未发布文章，Q11）。
     */
    @PostMapping("/articles/{articleId}/publish")
    public ApiResponse<PublishArticleResponse> publishArticle(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("文章已发布上线", articleService.publishArticle(siteId, articleId, principal));
    }

    /**
     * 逻辑删除未发布的文章草稿。
     */
    @DeleteMapping("/articles/{articleId}")
    public ApiResponse<Void> deleteArticle(
            @PathVariable Long siteId,
            @PathVariable Long articleId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        articleService.deleteArticleDraft(siteId, articleId, principal);
        return ApiResponse.ok("文章草稿已删除", null);
    }
}
