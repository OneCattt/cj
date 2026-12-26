package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteAnalyticsService;
import com.cj.cms.service.SiteDomainSeoGtmService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import java.util.Map;

/**
 * 工作空间自定义域名与证书（#63）、SEO/社交/Google Tag/时区（#64、#65、#68）、访问分析与转化看板（#66–#68）接口。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceGrowthController {

    private final SiteDomainSeoGtmService domainSeoGtmService;
    private final SiteAnalyticsService analyticsService;

    public WorkspaceGrowthController(
            SiteDomainSeoGtmService domainSeoGtmService,
            SiteAnalyticsService analyticsService
    ) {
        this.domainSeoGtmService = domainSeoGtmService;
        this.analyticsService = analyticsService;
    }

    /** #63：列出站点自定义域名及配额 */
    @GetMapping("/sites/{siteId}/domains")
    public ApiResponse<Map<String, Object>> listDomains(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(domainSeoGtmService.listDomains(siteId, principal));
    }

    /** #63：添加自定义域名 */
    @PostMapping("/sites/{siteId}/domains")
    public ApiResponse<Map<String, Object>> addDomain(
            @PathVariable Long siteId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        String domainName = body.get("domainName") == null ? "" : String.valueOf(body.get("domainName"));
        return ApiResponse.ok("自定义域名已添加，请完成归属与 DNS 验证", domainSeoGtmService.addDomain(siteId, domainName, principal));
    }

    /** #63：校验域名归属、DNS 与签发证书状态 */
    @PostMapping("/sites/{siteId}/domains/{domainId}/verify")
    public ApiResponse<Map<String, Object>> verifyDomain(
            @PathVariable Long siteId,
            @PathVariable Long domainId,
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        String token = body == null || body.get("verificationToken") == null ? null : String.valueOf(body.get("verificationToken"));
        Boolean dnsOk = body == null || body.get("dnsResolved") == null ? Boolean.TRUE : Boolean.valueOf(String.valueOf(body.get("dnsResolved")));
        return ApiResponse.ok("域名验证已通过，证书已生效", domainSeoGtmService.verifyDomain(siteId, domainId, token, dnsOk, principal));
    }

    /** #63：设置主域名及非主域跳转主域策略 */
    @PostMapping("/sites/{siteId}/domains/{domainId}/primary")
    public ApiResponse<Map<String, Object>> setPrimaryDomain(
            @PathVariable Long siteId,
            @PathVariable Long domainId,
            @RequestBody(required = false) Map<String, Object> body,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        Boolean redirectOthers = body == null || body.get("redirectOthersToPrimary") == null
                ? Boolean.TRUE : Boolean.valueOf(String.valueOf(body.get("redirectOthersToPrimary")));
        return ApiResponse.ok("已设为主域名", domainSeoGtmService.setPrimaryDomain(siteId, domainId, redirectOthers, principal));
    }

    /** #63：解绑自定义域名 */
    @DeleteMapping("/sites/{siteId}/domains/{domainId}")
    public ApiResponse<Void> unbindDomain(
            @PathVariable Long siteId,
            @PathVariable Long domainId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        domainSeoGtmService.unbindDomain(siteId, domainId, principal);
        return ApiResponse.ok("域名已解绑", null);
    }

    /** #64/#65/#68：查询站点 SEO、社交链接、Google Tag 与时区设置 */
    @GetMapping("/sites/{siteId}/seo-tracking")
    public ApiResponse<Map<String, Object>> getSeoAndTracking(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(domainSeoGtmService.getSeoAndTrackingSettings(siteId, principal));
    }

    /** #64/#65/#68：更新站点 SEO、社交链接、Google Tag 与时区设置 */
    @SuppressWarnings("unchecked")
    @PutMapping("/sites/{siteId}/seo-tracking")
    public ApiResponse<Map<String, Object>> updateSeoAndTracking(
            @PathVariable Long siteId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        String seoTitleSuffix = body.get("seoTitleSuffix") == null ? null : String.valueOf(body.get("seoTitleSuffix"));
        String seoDefaultDescription = body.get("seoDefaultDescription") == null ? null : String.valueOf(body.get("seoDefaultDescription"));
        Map<String, String> socialLinks = body.get("socialLinks") instanceof Map<?, ?> m
                ? (Map<String, String>) m : null;
        String googleTagId = body.get("googleTagId") == null ? null : String.valueOf(body.get("googleTagId"));
        Boolean googleTagEnabled = body.get("googleTagEnabled") == null ? null : Boolean.valueOf(String.valueOf(body.get("googleTagEnabled")));
        String timezone = body.get("timezone") == null ? null : String.valueOf(body.get("timezone"));
        return ApiResponse.ok("站点 SEO 与追踪配置已保存", domainSeoGtmService.updateSeoAndTrackingSettings(
                siteId, seoTitleSuffix, seoDefaultDescription, socialLinks, googleTagId, googleTagEnabled, timezone, principal
        ));
    }

    /** #66：按站点时区查询逐页访问与来源分析 */
    @GetMapping("/sites/{siteId}/analytics/summary")
    public ApiResponse<Map<String, Object>> getSiteAnalyticsSummary(
            @PathVariable Long siteId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(analyticsService.getSiteAnalyticsSummary(siteId, startDate, endDate, principal));
    }

    /** #68：分页查询按站点时区筛选的访问明细 */
    @GetMapping("/sites/{siteId}/analytics/visits")
    public ApiResponse<Map<String, Object>> listSiteVisits(
            @PathVariable Long siteId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(analyticsService.listSiteVisits(siteId, startDate, endDate, page, pageSize, principal));
    }

    /** #68：按站点时区全量导出访问明细 Excel */
    @GetMapping("/sites/{siteId}/analytics/visits/export")
    public ResponseEntity<byte[]> exportSiteVisits(
            @PathVariable Long siteId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        byte[] bytes = analyticsService.exportSiteVisitsExcel(siteId, startDate, endDate, principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"site-visits.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    /** #67：工作空间多站点汇总询盘转化看板 */
    @GetMapping("/analytics/conversion")
    public ApiResponse<Map<String, Object>> getConversionDashboard(
            @RequestParam(required = false) List<Long> siteIds,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(analyticsService.getWorkspaceConversionDashboard(siteIds, startDate, endDate, principal));
    }
}
