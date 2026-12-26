package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.storage.MediaStorageGateway;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 自定义域名与证书（#63）、搜索收录与社交入口（#64）、按站点配置 Google Tag（#65）及站点时区配置（#68）服务。
 */
@Service
public class SiteDomainSeoGtmService {

    private static final Logger log = LoggerFactory.getLogger(SiteDomainSeoGtmService.class);
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("^(?=.{3,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$");
    private static final Pattern GOOGLE_TAG_PATTERN = Pattern.compile("^(G-[A-Z0-9]{6,16}|GTM-[A-Z0-9]{5,12}|AW-[0-9]{6,15})$");

    private final SiteMapper siteMapper;
    private final WorkspaceMapper workspaceMapper;
    private final SiteCustomDomainMapper domainMapper;
    private final SitePageMapper sitePageMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteArticleMapper siteArticleMapper;
    private final SitePagePublishService sitePagePublishService;
    private final MediaStorageGateway mediaStorageGateway;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteDomainSeoGtmService(
            SiteMapper siteMapper,
            WorkspaceMapper workspaceMapper,
            SiteCustomDomainMapper domainMapper,
            SitePageMapper sitePageMapper,
            SiteProductMapper siteProductMapper,
            SiteArticleMapper siteArticleMapper,
            SitePagePublishService sitePagePublishService,
            MediaStorageGateway mediaStorageGateway,
            SiteCacheRevalidationService siteCacheRevalidationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.workspaceMapper = workspaceMapper;
        this.domainMapper = domainMapper;
        this.sitePageMapper = sitePageMapper;
        this.siteProductMapper = siteProductMapper;
        this.siteArticleMapper = siteArticleMapper;
        this.sitePagePublishService = sitePagePublishService;
        this.mediaStorageGateway = mediaStorageGateway;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /** #63：列出站点已绑定自定义域名及配额 */
    public Map<String, Object> listDomains(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        Workspace ws = workspaceMapper.selectById(workspaceId);
        int maxDomains = ws == null || ws.getMaxDomainsPerSite() == null ? 5 : ws.getMaxDomainsPerSite();
        List<SiteCustomDomain> domains = domainMapper.selectList(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getSiteId, site.getId())
                        .eq(SiteCustomDomain::getWorkspaceId, workspaceId)
                        .orderByDesc(SiteCustomDomain::getIsPrimary)
                        .orderByAsc(SiteCustomDomain::getId)
        );
        return Map.of(
                "siteId", String.valueOf(site.getId()),
                "testDomain", site.getTestDomain(),
                "maxDomainsPerSite", maxDomains,
                "usedDomains", domains.size(),
                "domains", domains.stream().map(this::toDomainMap).toList()
        );
    }

    /** #63：添加自定义域名（校验格式、单站配额、全局防占用，并生成归属 TXT 校验令牌） */
    public Map<String, Object> addDomain(Long siteId, String rawDomain, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        String domain = normalizeDomain(rawDomain);
        if (!DOMAIN_PATTERN.matcher(domain).matches()) {
            throw BusinessException.badRequest("请输入合法的自定义域名（如 www.example.com）");
        }
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            Workspace ws = workspaceMapper.selectByIdForUpdate(workspaceId);
            int maxDomains = ws == null || ws.getMaxDomainsPerSite() == null ? 5 : ws.getMaxDomainsPerSite();

            Long siteCount = domainMapper.selectCount(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getSiteId, site.getId())
            );
            if (siteCount != null && siteCount >= maxDomains) {
                throw BusinessException.conflict("当前站点自定义域名数量已达配额上限（" + maxDomains + " 个）");
            }

            SiteCustomDomain conflict = domainMapper.selectOne(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getDomainName, domain)
                            .last("LIMIT 1")
            );
            if (conflict != null) {
                throw BusinessException.conflict("该域名已被其他站点绑定，请先从原站点解绑后再换绑");
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SiteCustomDomain entity = new SiteCustomDomain();
            entity.setWorkspaceId(workspaceId);
            entity.setSiteId(site.getId());
            entity.setDomainName(domain);
            entity.setVerificationToken("cj-verify-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            entity.setOwnershipVerified(0);
            entity.setDnsStatus("PENDING");
            entity.setSslStatus("PENDING");
            entity.setIsPrimary(0);
            entity.setRedirectToPrimary(1);
            entity.setCreateUserId(principal.userId());
            entity.setUpdateUserId(principal.userId());
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            entity.setIsDeleted(0);
            domainMapper.insert(entity);

            log.info("新增站点自定义域名: workspaceId={}, siteId={}, domain={}", workspaceId, site.getId(), domain);
            return toDomainMap(entity);
        });
    }

    /** #63：校验域名归属 TXT、DNS 与签发证书状态（验证通过后可公开解析及签发 TLS） */
    public Map<String, Object> verifyDomain(
            Long siteId,
            Long domainId,
            String providedToken,
            Boolean dnsResolved,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteCustomDomain entity = findOwnedDomain(domainId, site.getId(), workspaceId);
            if (providedToken != null && !providedToken.isBlank()
                    && !entity.getVerificationToken().equals(providedToken.trim())) {
                throw BusinessException.badRequest("域名归属 TXT 校验令牌不匹配");
            }
            if (Boolean.FALSE.equals(dnsResolved)) {
                throw BusinessException.conflict("尚未检测到域名 DNS CNAME/A 解析生效，请完成解析后重试");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            entity.setOwnershipVerified(1);
            entity.setDnsStatus("VERIFIED");
            entity.setSslStatus(site.isPubliclyAvailableAt(now) ? "ACTIVE" : "REVOKED");
            entity.setVerifiedTime(now);
            entity.setUpdateUserId(principal.userId());
            entity.setUpdateTime(now);
            domainMapper.updateById(entity);
            siteCacheRevalidationService.bumpSiteCacheEpoch(workspaceId, site.getId(), "DOMAIN_VERIFIED", List.of("/"));
            return toDomainMap(entity);
        });
    }

    /** #63：设置站点主域名及非主域 301 跳转主域策略 */
    public Map<String, Object> setPrimaryDomain(
            Long siteId,
            Long domainId,
            Boolean redirectOthersToPrimary,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteCustomDomain target = findOwnedDomain(domainId, site.getId(), workspaceId);
            if (target.getOwnershipVerified() == null || target.getOwnershipVerified() != 1) {
                throw BusinessException.conflict("请先完成域名归属与 DNS 验证后再设为主域名");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            List<SiteCustomDomain> all = domainMapper.selectList(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getSiteId, site.getId())
            );
            int redirectFlag = Boolean.FALSE.equals(redirectOthersToPrimary) ? 0 : 1;
            for (SiteCustomDomain d : all) {
                if (d.getId().equals(target.getId())) {
                    d.setIsPrimary(1);
                    d.setRedirectToPrimary(0);
                } else {
                    d.setIsPrimary(0);
                    d.setRedirectToPrimary(redirectFlag);
                }
                d.setUpdateUserId(principal.userId());
                d.setUpdateTime(now);
                domainMapper.updateById(d);
            }
            siteCacheRevalidationService.bumpSiteCacheEpoch(workspaceId, site.getId(), "PRIMARY_DOMAIN_SWITCH", List.of("/"));
            return toDomainMap(domainMapper.selectById(target.getId()));
        });
    }

    /** #63：逻辑解绑自定义域名（解绑后立即释放域名供其他站点安全换绑且绝不串站） */
    public void unbindDomain(Long siteId, Long domainId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteCustomDomain target = findOwnedDomain(domainId, site.getId(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            target.setSslStatus("REVOKED");
            target.setIsPrimary(0);
            target.setUpdateUserId(principal.userId());
            target.setUpdateTime(now);
            domainMapper.updateById(target);
            // MyBatis-Plus @TableLogic 逻辑删除（is_deleted=1）
            domainMapper.deleteById(target.getId());
            mediaStorageGateway.revokeAllPublishedDisplayForSite(workspaceId, site.getId());
            siteCacheRevalidationService.bumpSiteCacheEpoch(workspaceId, site.getId(), "DOMAIN_UNBIND", List.of("/"));
            log.info("解绑站点自定义域名: workspaceId={}, siteId={}, domain={}", workspaceId, site.getId(), target.getDomainName());
        });
    }

    /** #64 & #65 & #68：读取站点 SEO、社交链接、Google Tag 与时区设置 */
    public Map<String, Object> getSeoAndTrackingSettings(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("siteId", String.valueOf(site.getId()));
        out.put("timezone", site.getTimezone() == null ? "Asia/Shanghai" : site.getTimezone());
        out.put("seoTitleSuffix", site.getSeoTitleSuffix() == null ? "" : site.getSeoTitleSuffix());
        out.put("seoDefaultDescription", site.getSeoDefaultDescription() == null ? "" : site.getSeoDefaultDescription());
        out.put("socialLinksJson", site.getSocialLinksJson() == null ? "{}" : site.getSocialLinksJson());
        out.put("googleTagId", site.getGoogleTagId() == null ? "" : site.getGoogleTagId());
        out.put("googleTagEnabled", site.getGoogleTagEnabled() != null && site.getGoogleTagEnabled() == 1);
        return out;
    }

    /** #64 & #65 & #68：更新站点 SEO、社交链接、Google Tag（严格校验格式、拒绝任意脚本）及站点时区 */
    public Map<String, Object> updateSeoAndTrackingSettings(
            Long siteId,
            String seoTitleSuffix,
            String seoDefaultDescription,
            Map<String, String> socialLinks,
            String googleTagId,
            Boolean googleTagEnabled,
            String timezone,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String cleanTagId = googleTagId == null ? "" : googleTagId.trim().toUpperCase(Locale.ROOT);
        if (!cleanTagId.isEmpty() && !GOOGLE_TAG_PATTERN.matcher(cleanTagId).matches()) {
            throw BusinessException.badRequest("Google Tag ID 格式无效（仅允许 G-XXXXXX / GTM-XXXXXX / AW-XXXXXX，禁止输入任意脚本）");
        }
        if (Boolean.TRUE.equals(googleTagEnabled) && cleanTagId.isEmpty()) {
            throw BusinessException.badRequest("启用 Google Tag 前请填写有效的测量 ID");
        }

        String validatedTz = null;
        if (timezone != null && !timezone.isBlank()) {
            try {
                validatedTz = ZoneId.of(timezone.trim()).getId();
            } catch (Exception ex) {
                throw BusinessException.badRequest("无效的站点时区标识：" + timezone);
            }
        }

        Map<String, String> safeSocial = new LinkedHashMap<>();
        if (socialLinks != null) {
            for (Map.Entry<String, String> entry : socialLinks.entrySet()) {
                String k = entry.getKey() == null ? "" : entry.getKey().trim().toLowerCase(Locale.ROOT);
                String v = entry.getValue() == null ? "" : entry.getValue().trim();
                if (v.isEmpty()) continue;
                if (v.toLowerCase(Locale.ROOT).contains("<script") || v.toLowerCase(Locale.ROOT).startsWith("javascript:")) {
                    throw BusinessException.badRequest("社交链接禁止包含可执行脚本：" + k);
                }
                if ("whatsapp".equals(k) && !v.startsWith("http://") && !v.startsWith("https://")) {
                    String digits = v.replaceAll("[^0-9]", "");
                    if (!digits.isEmpty()) {
                        v = "https://wa.me/" + digits;
                    }
                }
                safeSocial.put(k, SitePagePublishService.sanitizeUrlValue(v));
            }
        }

        final String finalTz = validatedTz;
        final String finalSocialJson = toJson(safeSocial);
        Site updated = transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            if (seoTitleSuffix != null) {
                site.setSeoTitleSuffix(SitePagePublishService.sanitizePlainText(seoTitleSuffix.trim()));
            }
            if (seoDefaultDescription != null) {
                site.setSeoDefaultDescription(SitePagePublishService.sanitizePlainText(seoDefaultDescription.trim()));
            }
            if (socialLinks != null) {
                site.setSocialLinksJson(finalSocialJson);
            }
            if (googleTagId != null) {
                site.setGoogleTagId(cleanTagId);
            }
            if (googleTagEnabled != null) {
                site.setGoogleTagEnabled(Boolean.TRUE.equals(googleTagEnabled) ? 1 : 0);
            }
            if (finalTz != null) {
                site.setTimezone(finalTz);
            }
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            siteMapper.updateById(site);
            return site;
        });

        auditLogService.recordIfImpersonating(principal, "SITE_SEO_GTM_UPDATE", updated.getId(), "SITE",
                String.valueOf(updated.getId()), Map.of("googleTagId", updated.getGoogleTagId(), "timezone", updated.getTimezone()));
        return getSeoAndTrackingSettings(updated.getId(), principal);
    }

    /**
     * #64：生成站点公开 sitemap.xml（仅收录已发布页面、已发布产品与已发布文章，草稿绝不进入站点地图；停服站点返回 404）。
     */
    public String buildPublicSitemapXml(String rawHost) {
        String host = SitePagePublishService.normalizeHost(rawHost);
        Site site = sitePagePublishService.findPublicSiteByHost(host);
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }
        String canonicalHost = resolveCanonicalHost(site, host);
        String base = "https://" + canonicalHost;

        List<SitePage> publishedPages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getPublishStatus, "PUBLISHED")
                        .orderByAsc(SitePage::getSortOrder)
        );
        List<SiteProduct> publishedProducts = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, site.getId())
                        .eq(SiteProduct::getPublishStatus, "PUBLISHED")
        );
        List<SiteArticle> publishedArticles = siteArticleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, site.getId())
                        .eq(SiteArticle::getPublishStatus, "PUBLISHED")
        );

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (SitePage p : publishedPages) {
            String loc = "/".equals(p.getPath()) ? base + "/" : base + p.getPath();
            xml.append("  <url><loc>").append(escapeXml(loc)).append("</loc></url>\n");
        }
        for (SiteProduct prod : publishedProducts) {
            xml.append("  <url><loc>").append(escapeXml(base + "/products/" + prod.getSlug())).append("</loc></url>\n");
        }
        for (SiteArticle art : publishedArticles) {
            xml.append("  <url><loc>").append(escapeXml(base + "/articles/" + art.getSlug())).append("</loc></url>\n");
        }
        xml.append("</urlset>\n");
        return xml.toString();
    }

    /** #64：生成站点 robots.txt */
    public String buildPublicRobotsTxt(String rawHost) {
        String host = SitePagePublishService.normalizeHost(rawHost);
        Site site = sitePagePublishService.findPublicSiteByHost(host);
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }
        String canonicalHost = resolveCanonicalHost(site, host);
        return "User-agent: *\nAllow: /\nSitemap: https://" + canonicalHost + "/sitemap.xml\n";
    }

    private String resolveCanonicalHost(Site site, String fallbackHost) {
        SiteCustomDomain primary = domainMapper.selectOne(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getSiteId, site.getId())
                        .eq(SiteCustomDomain::getOwnershipVerified, 1)
                        .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                        .eq(SiteCustomDomain::getIsPrimary, 1)
                        .last("LIMIT 1")
        );
        return primary != null ? primary.getDomainName() : fallbackHost;
    }

    private Map<String, Object> toDomainMap(SiteCustomDomain d) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", String.valueOf(d.getId()));
        map.put("siteId", String.valueOf(d.getSiteId()));
        map.put("domainName", d.getDomainName());
        map.put("verificationToken", d.getVerificationToken());
        map.put("ownershipVerified", d.getOwnershipVerified() != null && d.getOwnershipVerified() == 1);
        map.put("dnsStatus", d.getDnsStatus());
        map.put("sslStatus", d.getSslStatus());
        map.put("primary", d.getIsPrimary() != null && d.getIsPrimary() == 1);
        map.put("redirectToPrimary", d.getRedirectToPrimary() != null && d.getRedirectToPrimary() == 1);
        map.put("verifiedTime", d.getVerifiedTime());
        map.put("createTime", d.getCreateTime());
        return map;
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectById(siteId);
        if (site == null || !workspaceId.equals(site.getWorkspaceId())) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private SiteCustomDomain findOwnedDomain(Long domainId, Long siteId, Long workspaceId) {
        SiteCustomDomain d = domainMapper.selectOne(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getId, domainId)
                        .eq(SiteCustomDomain::getSiteId, siteId)
                        .eq(SiteCustomDomain::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (d == null) {
            throw BusinessException.notFound("自定义域名记录不存在");
        }
        return d;
    }

    private String normalizeDomain(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        s = s.replaceFirst("^https?://", "");
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(0, colon);
        return s;
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }
}
