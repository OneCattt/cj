package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.PublicProductDetailResponse;
import com.cj.cms.dto.PublicProductListResponse;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.service.ProductPublishService;
import com.cj.cms.service.SitePagePublishService;
import com.cj.cms.service.WorkspaceMediaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访客公开站点解析接口（Q6、Q49、Q58）。
 * 仅按访问域名与路径返回服务正常且已发布的页面快照；未发布页面、草稿及停服站点统一返回 404。
 */
@RestController
@RequestMapping("/api/public")
public class PublicSiteController {

    private final SitePagePublishService sitePagePublishService;
    private final ProductPublishService productPublishService;

    public PublicSiteController(
            SitePagePublishService sitePagePublishService,
            ProductPublishService productPublishService
    ) {
        this.sitePagePublishService = sitePagePublishService;
        this.productPublishService = productPublishService;
    }

    /**
     * 按访问域名与路径查询已发布页面内容。
     * 优先使用显式传入的 {@code host} 参数（供共享 Next.js 渲染服务透传访客请求域名），
     * 未传入时回退读取 {@code X-Forwarded-Host} 或 {@code Host} 请求头。
     */
    @GetMapping("/pages")
    public ResponseEntity<ApiResponse<PublicSitePageResponse>> resolvePage(
            @RequestParam(name = "host", required = false) String host,
            @RequestParam(name = "path", required = false, defaultValue = "/") String path,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicSitePageResponse page = sitePagePublishService.resolvePublicPage(effectiveHost, path);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(page));
    }

    /**
     * 按访问域名查询已发布产品列表（仅返回已发布快照，与详情同版本一致，不暴露未发布产品，Q11、Q49）。
     */
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<PublicProductListResponse>> resolveProducts(
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicProductListResponse products = productPublishService.resolvePublicProducts(effectiveHost);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(products));
    }

    /**
     * 按访问域名与 slug 查询单个已发布产品详情（未发布产品返回 404，Q11、Q49）。
     */
    @GetMapping("/products/{slug}")
    public ResponseEntity<ApiResponse<PublicProductDetailResponse>> resolveProductDetail(
            @PathVariable String slug,
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicProductDetailResponse detail = productPublishService.resolvePublicProductDetail(effectiveHost, slug);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(detail));
    }

    /**
     * 按访问域名受控读取已发布产品引用的公开图片，未发布产品图片返回 404（Q11、Q48、Q49）。
     */
    @GetMapping("/media/{assetId}")
    public ResponseEntity<byte[]> getPublicMedia(
            @PathVariable Long assetId,
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        WorkspaceMediaService.LoadedMedia loaded = productPublishService.loadPublicProductMedia(effectiveHost, assetId);
        MediaType mediaType = MediaType.parseMediaType(loaded.asset().getContentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(loaded.bytes());
    }

    /**
     * 供 Caddy On-Demand TLS {@code ask} 回调校验域名归属与服务状态（Q51、Q58）。
     * 仅返回 HTTP 200（允许签发证书）或 HTTP 404（拒绝签发），不泄露站点明细。
     */
    @GetMapping("/tls/verify")
    public ResponseEntity<Void> verifyTlsDomain(@RequestParam(name = "domain", required = false) String domain) {
        if (sitePagePublishService.isDomainAllowedForTls(domain)) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }

    private String resolveEffectiveHost(String explicitHost, HttpServletRequest request) {
        if (explicitHost != null && !explicitHost.isBlank()) {
            return explicitHost;
        }
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        if (forwardedHost != null && !forwardedHost.isBlank()) {
            return forwardedHost;
        }
        return request.getHeader(HttpHeaders.HOST);
    }
}
