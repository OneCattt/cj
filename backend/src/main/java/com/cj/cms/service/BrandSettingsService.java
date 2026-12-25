package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.PlatformBrandResponse;
import com.cj.cms.dto.SiteBrandSettingsResponse;
import com.cj.cms.dto.UpdatePlatformBrandRequest;
import com.cj.cms.dto.UpdateSiteBrandRequest;
import com.cj.cms.entity.PlatformBrandConfig;
import com.cj.cms.entity.Site;
import com.cj.cms.mapper.PlatformBrandConfigMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 平台品牌集中配置与客户独立站品牌/联系方式管理服务（Issue #13 · Q44、Q52、Q59）。
 * 平台品牌与独立站品牌完全隔离，更新平台品牌绝不覆盖任何客户独立站已发布或草稿品牌信息。
 */
@Service
public class BrandSettingsService {

    private static final long PLATFORM_BRAND_ID = 1L;

    private final PlatformBrandConfigMapper platformBrandMapper;
    private final SiteMapper siteMapper;
    private final SystemAuditLogService auditLogService;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public BrandSettingsService(
            PlatformBrandConfigMapper platformBrandMapper,
            SiteMapper siteMapper,
            SystemAuditLogService auditLogService,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.platformBrandMapper = platformBrandMapper;
        this.siteMapper = siteMapper;
        this.auditLogService = auditLogService;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 读取平台品牌集中配置（公开可读，供平台后台与客户工作台展示平台名称、Logo 与版权）。
     */
    public PlatformBrandResponse getPlatformBrand() {
        PlatformBrandConfig cfg = platformBrandMapper.selectById(PLATFORM_BRAND_ID);
        PlatformBrandResponse resp = new PlatformBrandResponse();
        if (cfg == null) {
            resp.setPlatformName(cjProperties.getBrand().getName());
            resp.setLogoUrl("");
            resp.setCopyrightText("© 2026 " + cjProperties.getBrand().getName());
            resp.setPlatformDomain(cjProperties.getSite().getTestDomainSuffix());
            resp.setDefaultAdminLocale("zh-CN");
            return resp;
        }
        resp.setPlatformName(cfg.getPlatformName());
        resp.setLogoUrl(cfg.getLogoUrl() == null ? "" : cfg.getLogoUrl());
        resp.setCopyrightText(cfg.getCopyrightText() == null ? "" : cfg.getCopyrightText());
        resp.setPlatformDomain(cfg.getPlatformDomain() == null ? "" : cfg.getPlatformDomain());
        resp.setDefaultAdminLocale(cfg.getDefaultAdminLocale() == null ? "zh-CN" : cfg.getDefaultAdminLocale());
        resp.setUpdateTime(cfg.getUpdateTime());
        return resp;
    }

    /**
     * 平台管理员更新平台品牌配置，绝不改动任何客户独立站品牌数据（Q52）。
     */
    public PlatformBrandResponse updatePlatformBrand(UpdatePlatformBrandRequest request, AuthPrincipal operator) {
        String platformName = request.getPlatformName().trim();
        String logoUrl = validateSafeUrl(request.getLogoUrl(), "平台 Logo 地址");
        String copyright = safeTrim(request.getCopyrightText(), 255);
        String domain = safeTrim(request.getPlatformDomain(), 160).toLowerCase(Locale.ROOT);

        return transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            PlatformBrandConfig cfg = platformBrandMapper.selectById(PLATFORM_BRAND_ID);
            if (cfg == null) {
                cfg = new PlatformBrandConfig();
                cfg.setId(PLATFORM_BRAND_ID);
                cfg.setDefaultAdminLocale("zh-CN");
                cfg.setCreateUserId(operator.userId());
                cfg.setCreateTime(now);
                cfg.setIsDeleted(0);
                cfg.setPlatformName(platformName);
                cfg.setLogoUrl(logoUrl);
                cfg.setCopyrightText(copyright);
                cfg.setPlatformDomain(domain);
                cfg.setUpdateUserId(operator.userId());
                cfg.setUpdateTime(now);
                platformBrandMapper.insert(cfg);
            } else {
                cfg.setPlatformName(platformName);
                cfg.setLogoUrl(logoUrl);
                cfg.setCopyrightText(copyright);
                cfg.setPlatformDomain(domain);
                cfg.setUpdateUserId(operator.userId());
                cfg.setUpdateTime(now);
                platformBrandMapper.updateById(cfg);
            }

            auditLogService.record(
                    operator,
                    "PLATFORM_BRAND_UPDATE",
                    null,
                    null,
                    "PLATFORM_BRAND",
                    String.valueOf(PLATFORM_BRAND_ID),
                    "更新平台品牌设置",
                    Map.of("platformName", platformName, "platformDomain", domain)
            );
            return getPlatformBrand();
        });
    }

    /**
     * 获取客户独立站品牌与联系方式配置（草稿与已发布快照）。
     */
    public SiteBrandSettingsResponse getSiteBrand(Long siteId, AuthPrincipal principal) {
        Site site = findOwnedActiveSite(siteId, principal);
        return toSiteBrandResponse(site);
    }

    /**
     * 保存客户独立站品牌与联系方式草稿（仅改草稿，发布前不影响线上公开站）。
     */
    public SiteBrandSettingsResponse updateSiteBrandDraft(
            Long siteId,
            UpdateSiteBrandRequest request,
            AuthPrincipal principal
    ) {
        String logoUrl = validateSafeUrl(request.getLogoUrl(), "站点 Logo 地址");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("brandName", safeTrim(request.getBrandName(), 128));
        payload.put("logoUrl", logoUrl);
        payload.put("copyrightText", safeTrim(request.getCopyrightText(), 255));
        payload.put("contactEmail", safeTrim(request.getContactEmail(), 160));
        payload.put("contactPhone", safeTrim(request.getContactPhone(), 64));
        payload.put("whatsapp", safeTrim(request.getWhatsapp(), 64));
        payload.put("address", safeTrim(request.getAddress(), 255));
        String draftJson = writeJson(payload);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedActiveSiteForUpdate(siteId, principal);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            site.setBrandDraftJson(draftJson);
            if (request.getDefaultLanguage() != null && !request.getDefaultLanguage().isBlank()) {
                site.setDefaultLanguage(request.getDefaultLanguage().trim());
            }
            if (request.getTimezone() != null && !request.getTimezone().isBlank()) {
                site.setTimezone(request.getTimezone().trim());
            }
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_BRAND_DRAFT_UPDATE",
                    site.getId(),
                    "SITE",
                    String.valueOf(site.getId()),
                    Map.of("brandName", payload.get("brandName"))
            );
            return toSiteBrandResponse(site);
        });
    }

    /**
     * 发布客户独立站品牌与联系方式到线上快照，使访客站立即展示客户品牌与联系方式。
     */
    public SiteBrandSettingsResponse publishSiteBrand(Long siteId, AuthPrincipal principal) {
        return transactionTemplate.execute(status -> {
            Site site = findOwnedActiveSiteForUpdate(siteId, principal);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            String draft = site.getBrandDraftJson();
            if (draft == null || draft.isBlank()) {
                draft = writeJson(Map.of(
                        "brandName", site.getName(),
                        "logoUrl", "",
                        "copyrightText", "© " + now.getYear() + " " + site.getName(),
                        "contactEmail", "",
                        "contactPhone", "",
                        "whatsapp", "",
                        "address", ""
                ));
                site.setBrandDraftJson(draft);
            }
            site.setBrandPublishedJson(draft);
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_BRAND_PUBLISH",
                    site.getId(),
                    "SITE",
                    String.valueOf(site.getId()),
                    Map.of("siteName", site.getName())
            );
            return toSiteBrandResponse(site);
        });
    }

    private Site findOwnedActiveSite(Long siteId, AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, principal.workspaceId())
                        .eq(Site::getInRecycleBin, 0)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private Site findOwnedActiveSiteForUpdate(Long siteId, AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        Site site = siteMapper.selectByIdForUpdate(siteId);
        if (site == null
                || !principal.workspaceId().equals(site.getWorkspaceId())
                || (site.getInRecycleBin() != null && site.getInRecycleBin() == 1)) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private String validateSafeUrl(String rawUrl, String fieldLabel) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://") || trimmed.startsWith("/")) {
            return trimmed;
        }
        throw BusinessException.badRequest(fieldLabel + "仅支持 https://、http:// 或站内相对路径");
    }

    private SiteBrandSettingsResponse toSiteBrandResponse(Site site) {
        SiteBrandSettingsResponse resp = new SiteBrandSettingsResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setBrandDraftJson(site.getBrandDraftJson());
        resp.setBrandPublishedJson(site.getBrandPublishedJson());
        resp.setUpdateTime(site.getUpdateTime());
        return resp;
    }

    private String safeTrim(String value, int maxLen) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化品牌配置失败", ex);
        }
    }
}
