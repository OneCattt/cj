package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.PlatformBrandResponse;
import com.cj.cms.dto.PublicArticleDetailResponse;
import com.cj.cms.dto.PublicArticleListResponse;
import com.cj.cms.dto.PublicContactFormResponse;
import com.cj.cms.dto.PublicProductDetailResponse;
import com.cj.cms.dto.PublicProductListResponse;
import com.cj.cms.dto.PublicRedirectLookupResponse;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.dto.SubmitInquiryRequest;
import com.cj.cms.dto.SubmitInquiryResponse;
import com.cj.cms.service.BrandSettingsService;
import com.cj.cms.service.ProductPublishService;
import com.cj.cms.service.SiteAnalyticsService;
import com.cj.cms.service.SiteCacheRevalidationService;
import com.cj.cms.service.SiteDomainSeoGtmService;
import com.cj.cms.service.SiteFormService;
import com.cj.cms.service.SiteInquiryService;
import com.cj.cms.service.SiteMultilingualService;
import com.cj.cms.service.SitePagePublishService;
import com.cj.cms.service.SiteThemeAndRedirectService;
import com.cj.cms.service.WorkspaceArticleService;
import com.cj.cms.service.WorkspaceMediaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final SiteInquiryService siteInquiryService;
    private final BrandSettingsService brandSettingsService;
    private final SiteFormService siteFormService;
    private final WorkspaceArticleService workspaceArticleService;
    private final SiteThemeAndRedirectService themeAndRedirectService;
    private final SiteMultilingualService siteMultilingualService;
    private final SiteDomainSeoGtmService siteDomainSeoGtmService;
    private final SiteAnalyticsService siteAnalyticsService;
    private final SiteCacheRevalidationService siteCacheRevalidationService;

    public PublicSiteController(
            SitePagePublishService sitePagePublishService,
            ProductPublishService productPublishService,
            SiteInquiryService siteInquiryService,
            BrandSettingsService brandSettingsService,
            SiteFormService siteFormService,
            WorkspaceArticleService workspaceArticleService,
            SiteThemeAndRedirectService themeAndRedirectService,
            SiteMultilingualService siteMultilingualService,
            SiteDomainSeoGtmService siteDomainSeoGtmService,
            SiteAnalyticsService siteAnalyticsService,
            SiteCacheRevalidationService siteCacheRevalidationService
    ) {
        this.sitePagePublishService = sitePagePublishService;
        this.productPublishService = productPublishService;
        this.siteInquiryService = siteInquiryService;
        this.brandSettingsService = brandSettingsService;
        this.siteFormService = siteFormService;
        this.workspaceArticleService = workspaceArticleService;
        this.themeAndRedirectService = themeAndRedirectService;
        this.siteMultilingualService = siteMultilingualService;
        this.siteDomainSeoGtmService = siteDomainSeoGtmService;
        this.siteAnalyticsService = siteAnalyticsService;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
    }

    /**
     * #79：访客站轻量站点状态与缓存版本号元信息（先校验域名归属、主域跳转与可用状态再读取对应 epoch 的缓存）。
     */
    @GetMapping("/site-meta")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> getPublicSiteMeta(
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(siteCacheRevalidationService.resolvePublicSiteMeta(effectiveHost)));
    }

    /**
     * 读取平台品牌集中配置（供管理后台与工作台登录页及顶栏动态展示，绝不作用于客户独立站，Q52）。
     */
    @GetMapping("/platform-brand")
    public ResponseEntity<ApiResponse<PlatformBrandResponse>> getPlatformBrand() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(brandSettingsService.getPlatformBrand()));
    }

    /**
     * 按访问域名与路径解析 301/302 重定向规则（Issue #27）。
     * 当 {@code format=json} 时返回 200 JSON 供 Next.js Middleware 执行精确跳转；否则直接返回 HTTP 301/302 与 Location 头。
     */
    @GetMapping("/redirects")
    public ResponseEntity<?> resolveRedirect(
            @RequestParam(name = "host", required = false) String host,
            @RequestParam(name = "path", required = false, defaultValue = "/") String path,
            @RequestParam(name = "format", required = false) String format,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        var match = themeAndRedirectService.resolvePublicRedirect(effectiveHost, path);
        if (match.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        PublicRedirectLookupResponse redirect = match.get();
        if ("json".equalsIgnoreCase(format)) {
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                    .body(ApiResponse.ok(redirect));
        }
        return ResponseEntity.status(redirect.getStatusCode())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.LOCATION, redirect.getTargetPath())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .build();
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
            @RequestParam(name = "lang", required = false) String lang,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicSitePageResponse page = sitePagePublishService.resolvePublicPage(effectiveHost, path);
        siteMultilingualService.applyPublicLanguageOverlay(page, lang);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host, Accept-Language")
                .body(ApiResponse.ok(page));
    }

    /**
     * 按访问域名与分类/标签/分页参数查询已发布产品列表（仅返回已发布快照，不暴露未发布产品，Issues #5、#14）。
     */
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<PublicProductListResponse>> resolveProducts(
            @RequestParam(name = "host", required = false) String host,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "12") int pageSize,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicProductListResponse products = productPublishService.resolvePublicProducts(
                effectiveHost, category, tag, keyword, page, pageSize
        );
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
     * 按访问域名与分类/标签/分页参数查询已发布文章列表（Issue #22）。
     */
    @GetMapping("/articles")
    public ResponseEntity<ApiResponse<PublicArticleListResponse>> resolveArticles(
            @RequestParam(name = "host", required = false) String host,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "12") int pageSize,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicArticleListResponse articles = workspaceArticleService.resolvePublicArticles(
                effectiveHost, category, tag, page, pageSize
        );
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(articles));
    }

    /**
     * 按访问域名与 slug 查询已发布文章详情（草稿文章返回 404，Issue #22）。
     */
    @GetMapping("/articles/{slug}")
    public ResponseEntity<ApiResponse<PublicArticleDetailResponse>> resolveArticleDetail(
            @PathVariable String slug,
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicArticleDetailResponse detail = workspaceArticleService.resolvePublicArticleDetail(effectiveHost, slug);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(detail));
    }

    /**
     * 按访问域名受控读取已发布产品或文章引用的公开图片（默认返回派生压缩图，Issues #5、#20、#22、#78）。
     * 先完成域名归属、站点状态与有效引用校验；满足 R2+CDN 试点且已落实撤图/停服失效保障时返回 302 跳转至不可变版本展示图，
     * 否则继续受控回源输出字节流，绝不绕过鉴权或公开私有原图桶。
     */
    @GetMapping("/media/{assetId}")
    public ResponseEntity<byte[]> getPublicMedia(
            @PathVariable Long assetId,
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        ProductPublishService.PublicMediaDelivery delivery = productPublishService.resolvePublicMediaDelivery(effectiveHost, assetId);
        if (delivery.cdnRedirectUrl() != null && !delivery.cdnRedirectUrl().isBlank()) {
            return ResponseEntity.status(302)
                    .header(HttpHeaders.LOCATION, delivery.cdnRedirectUrl())
                    .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                    .header("X-Media-Delivery", "cdn-redirect")
                    .header("X-Media-Variant", delivery.loadedMedia().variant())
                    .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                    .build();
        }
        WorkspaceMediaService.LoadedMedia loaded = delivery.loadedMedia();
        MediaType mediaType = MediaType.parseMediaType(loaded.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Media-Delivery", "origin-stream")
                .header("X-Media-Variant", loaded.variant())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(loaded.bytes());
    }

    /**
     * 按访问域名与表单标识查询已发布的自定义联系表单结构（Issue #16）。
     */
    @GetMapping("/forms")
    public ResponseEntity<ApiResponse<PublicContactFormResponse>> resolveContactForm(
            @RequestParam(name = "host", required = false) String host,
            @RequestParam(name = "formKey", required = false, defaultValue = "contact") String formKey,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        PublicContactFormResponse form = siteFormService.resolvePublicForm(effectiveHost, formKey);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .body(ApiResponse.ok(form));
    }

    /**
     * 买家在公开站点提交询盘（按访问域名识别站点，按 submissionKey 幂等防重，Issue #6）。
     */
    @PostMapping("/inquiries")
    public ResponseEntity<ApiResponse<SubmitInquiryResponse>> submitInquiry(
            @RequestParam(name = "host", required = false) String host,
            @Valid @RequestBody SubmitInquiryRequest requestBody,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        String clientIp = resolveClientIp(request);
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        SubmitInquiryResponse result = siteInquiryService.submitPublicInquiry(
                effectiveHost, requestBody, clientIp, userAgent
        );
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok("Inquiry submitted", result));
    }

    /**
     * #64：按访问域名输出站点公开 sitemap.xml（仅收录已发布页面/产品/文章，草稿不被收录）。
     */
    @GetMapping(value = "/seo/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> getPublicSitemap(
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .contentType(MediaType.APPLICATION_XML)
                .body(siteDomainSeoGtmService.buildPublicSitemapXml(effectiveHost));
    }

    /**
     * #64：按访问域名输出站点 robots.txt。
     */
    @GetMapping(value = "/seo/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getPublicRobots(
            @RequestParam(name = "host", required = false) String host,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.VARY, "Host, X-Forwarded-Host")
                .contentType(MediaType.TEXT_PLAIN)
                .body(siteDomainSeoGtmService.buildPublicRobotsTxt(effectiveHost));
    }

    /**
     * #66：公开站点访客访问采集接口（区分 AI 引荐与爬虫，站内跳转不丢来源）。
     */
    @PostMapping("/analytics/visit")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> recordVisit(
            @RequestParam(name = "host", required = false) String host,
            @RequestBody java.util.Map<String, Object> body,
            HttpServletRequest request
    ) {
        String effectiveHost = resolveEffectiveHost(host, request);
        String path = body.get("path") == null ? "/" : String.valueOf(body.get("path"));
        String visitorId = body.get("visitorId") == null ? null : String.valueOf(body.get("visitorId"));
        String sessionId = body.get("sessionId") == null ? null : String.valueOf(body.get("sessionId"));
        String region = body.get("countryRegion") == null ? null : String.valueOf(body.get("countryRegion"));
        String device = body.get("deviceType") == null ? null : String.valueOf(body.get("deviceType"));
        String referrer = body.get("referrerUrl") == null ? request.getHeader(HttpHeaders.REFERER) : String.valueOf(body.get("referrerUrl"));
        String ua = body.get("userAgent") == null ? request.getHeader(HttpHeaders.USER_AGENT) : String.valueOf(body.get("userAgent"));
        java.time.LocalDateTime occurredAt = null;
        if (body.get("occurredAtUtc") != null && !String.valueOf(body.get("occurredAtUtc")).isBlank()) {
            occurredAt = java.time.Instant.parse(String.valueOf(body.get("occurredAtUtc"))).atOffset(java.time.ZoneOffset.UTC).toLocalDateTime();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(siteAnalyticsService.recordPublicVisit(
                        effectiveHost, path, visitorId, sessionId, region, device, referrer, ua, occurredAt
                )));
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

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            int commaIdx = forwardedFor.indexOf(',');
            return (commaIdx >= 0 ? forwardedFor.substring(0, commaIdx) : forwardedFor).trim();
        }
        return request.getRemoteAddr();
    }
}
