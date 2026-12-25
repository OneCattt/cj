package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.dto.PublishPageResponse;
import com.cj.cms.dto.SitePageDraftResponse;
import com.cj.cms.dto.UpdateSitePageDraftRequest;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SitePageVersion;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SitePageVersionMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 站点页面草稿编辑、手动发布及访客域名解析服务（Q6、Q44、Q48、Q49、Q58）。
 */
@Service
public class SitePagePublishService {

    private static final Logger log = LoggerFactory.getLogger(SitePagePublishService.class);
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SiteMapper siteMapper;
    private final SitePageMapper sitePageMapper;
    private final SitePageVersionMapper sitePageVersionMapper;
    private final ProductPublishService productPublishService;
    private final SiteFormService siteFormService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SitePagePublishService(
            SiteMapper siteMapper,
            SitePageMapper sitePageMapper,
            SitePageVersionMapper sitePageVersionMapper,
            ProductPublishService productPublishService,
            SiteFormService siteFormService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.sitePageMapper = sitePageMapper;
        this.sitePageVersionMapper = sitePageVersionMapper;
        this.productPublishService = productPublishService;
        this.siteFormService = siteFormService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 获取指定页面的私有草稿内容，严格校验工作空间与站点归属（Q6、Q48）。
     */
    public SitePageDraftResponse getPageDraft(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        return toDraftResponse(site, page);
    }

    /**
     * 保存页面草稿，仅更新草稿标题与区块配置，不改变访客线上可见的已发布版本（Q6）。
     */
    public SitePageDraftResponse updatePageDraft(
            Long siteId,
            Long pageId,
            UpdateSitePageDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String normalizedTitle = request.getTitle().trim();
        String normalizedBlocksJson = validateAndNormalizeBlocksJson(request.getDraftBlocksJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            page.setTitle(normalizedTitle);
            page.setDraftBlocksJson(normalizedBlocksJson);
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_DRAFT_UPDATE",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("path", page.getPath(), "title", normalizedTitle)
            );
            return toDraftResponse(site, page);
        });
    }

    /**
     * 手动发布指定页面：基于当前草稿生成不可变版本快照，并切换线上可见版本（Q6、Q58）。
     */
    public PublishPageResponse publishPage(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }

            String validatedBlocks = validateAndNormalizeBlocksJson(page.getDraftBlocksJson());
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVersion = (page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo()) + 1;

            SitePageVersion snapshot = new SitePageVersion();
            snapshot.setWorkspaceId(workspaceId);
            snapshot.setSiteId(site.getId());
            snapshot.setPageId(page.getId());
            snapshot.setVersionNo(nextVersion);
            snapshot.setTitleSnapshot(page.getTitle());
            snapshot.setPathSnapshot(page.getPath());
            snapshot.setThemeConfigSnapshotJson(site.getThemeConfigJson());
            snapshot.setBlocksSnapshotJson(validatedBlocks);
            snapshot.setPublisherId(principal.userId());
            snapshot.setCreateUserId(principal.userId());
            snapshot.setUpdateUserId(principal.userId());
            snapshot.setCreateTime(now);
            snapshot.setUpdateTime(now);
            snapshot.setIsDeleted(0);
            sitePageVersionMapper.insert(snapshot);

            page.setPublishedTitle(page.getTitle());
            page.setPublishedBlocksJson(validatedBlocks);
            page.setPublishStatus(STATUS_PUBLISHED);
            page.setPublishedVersionNo(nextVersion);
            page.setLastPublishedTime(now);
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);

            if (!STATUS_PUBLISHED.equals(site.getPublishStatus())) {
                site.setPublishStatus(STATUS_PUBLISHED);
                site.setUpdateUserId(principal.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);
            }

            log.info("页面发布成功: workspaceId={}, siteId={}, pageId={}, path={}, versionNo={}",
                    workspaceId, site.getId(), page.getId(), page.getPath(), nextVersion);
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_PUBLISH",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("path", page.getPath(), "versionNo", nextVersion)
            );

            PublishPageResponse response = new PublishPageResponse();
            response.setPageId(String.valueOf(page.getId()));
            response.setSiteId(String.valueOf(site.getId()));
            response.setPath(page.getPath());
            response.setTestDomain(site.getTestDomain());
            response.setPublishedVersionNo(nextVersion);
            response.setPublishedTime(now);
            return response;
        });
    }

    /**
     * 按访客请求的域名与路径解析公开页面，仅返回服务正常且已发布的页面快照（Q6、Q49、Q58）。
     */
    public PublicSitePageResponse resolvePublicPage(String rawHost, String rawPath) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            throw BusinessException.notFound("未指定有效的访问域名");
        }
        String path = normalizePath(rawPath);

        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }

        SitePage page = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getPath, path)
                        .eq(SitePage::getPublishStatus, STATUS_PUBLISHED)
                        .last("LIMIT 1")
        );
        if (page == null || page.getPublishedBlocksJson() == null) {
            throw BusinessException.notFound("页面不存在或尚未发布");
        }

        List<com.cj.cms.dto.PublicProductListResponse.ProductItem> publishedProducts =
                productPublishService.listPublishedProductItems(site.getId());
        List<PublicSitePageResponse.NavItem> navItems =
                productPublishService.buildPublicNavPages(site.getId(), !publishedProducts.isEmpty());

        PublicSitePageResponse response = new PublicSitePageResponse();
        response.setSiteId(String.valueOf(site.getId()));
        response.setSiteName(site.getName());
        response.setHost(host);
        response.setDefaultLanguage(site.getDefaultLanguage());
        response.setTimezone(site.getTimezone());
        response.setThemeConfigJson(site.getThemeConfigJson());
        response.setSiteBrandJson(site.getBrandPublishedJson());
        response.setPageKey(page.getPageKey());
        response.setTitle(page.getPublishedTitle() != null ? page.getPublishedTitle() : page.getTitle());
        response.setPath(page.getPath());
        response.setPublishedVersionNo(page.getPublishedVersionNo() == null ? 1 : page.getPublishedVersionNo());
        response.setBlocksJson(page.getPublishedBlocksJson());
        response.setLastPublishedTime(page.getLastPublishedTime());
        response.setNavPages(navItems);
        response.setFeaturedProducts(publishedProducts);
        response.setContactForm(siteFormService.findPublishedPublicForm(
                site.getId(), SiteFormService.DEFAULT_CONTACT_FORM_KEY
        ));
        return response;
    }

    /**
     * 供 Caddy On-Demand TLS 回调校验：仅允许已存在且服务正常的站点测试域名签发 HTTPS 证书（Q51、Q58）。
     */
    public boolean isDomainAllowedForTls(String rawDomain) {
        String host = normalizeHost(rawDomain);
        if (host.isEmpty()) {
            return false;
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        return site != null && site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC));
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private SitePage findOwnedPage(Long pageId, Long siteId, Long workspaceId) {
        SitePage page = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getId, pageId)
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (page == null) {
            throw BusinessException.notFound("页面不存在或无权访问");
        }
        return page;
    }

    private String validateAndNormalizeBlocksJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw BusinessException.badRequest("区块配置不能为空");
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isArray()) {
                throw BusinessException.badRequest("区块配置必须为 JSON 数组");
            }
            for (JsonNode block : root) {
                if (!block.isObject()
                        || !block.path("id").isTextual() || block.path("id").asText().isBlank()
                        || !block.path("type").isTextual() || block.path("type").asText().isBlank()) {
                    throw BusinessException.badRequest("每个区块必须包含非空的 id 与 type 字段");
                }
                if (block.has("props") && !block.get("props").isNull() && !block.get("props").isObject()) {
                    throw BusinessException.badRequest("区块 props 必须为 JSON 对象");
                }
            }
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("区块配置 JSON 格式无效");
        }
    }

    private String normalizeHost(String rawHost) {
        if (rawHost == null) {
            return "";
        }
        String trimmed = rawHost.trim().toLowerCase(Locale.ROOT);
        int commaIdx = trimmed.indexOf(',');
        if (commaIdx >= 0) {
            trimmed = trimmed.substring(0, commaIdx).trim();
        }
        int colonIdx = trimmed.indexOf(':');
        if (colonIdx >= 0) {
            trimmed = trimmed.substring(0, colonIdx).trim();
        }
        return trimmed;
    }

    private String normalizePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return "/";
        }
        String path = rawPath.trim();
        int queryIdx = path.indexOf('?');
        if (queryIdx >= 0) {
            path = path.substring(0, queryIdx);
        }
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        path = path.replaceAll("/+", "/");
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    private SitePageDraftResponse toDraftResponse(Site site, SitePage page) {
        SitePageDraftResponse resp = new SitePageDraftResponse();
        resp.setId(String.valueOf(page.getId()));
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setTestDomain(site.getTestDomain());
        resp.setThemeConfigJson(site.getThemeConfigJson());
        resp.setPageKey(page.getPageKey());
        resp.setTitle(page.getTitle());
        resp.setPublishedTitle(page.getPublishedTitle());
        resp.setPath(page.getPath());
        resp.setHome(page.getIsHome() != null && page.getIsHome() == 1);
        resp.setPublishStatus(page.getPublishStatus());
        resp.setPublishedVersionNo(page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo());
        resp.setDraftBlocksJson(page.getDraftBlocksJson());
        resp.setLastPublishedTime(page.getLastPublishedTime());
        resp.setUpdateTime(page.getUpdateTime());
        return resp;
    }
}
