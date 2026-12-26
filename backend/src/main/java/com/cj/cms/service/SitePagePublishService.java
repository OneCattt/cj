package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.CreateSitePageRequest;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.dto.PublishPageResponse;
import com.cj.cms.dto.SitePageDraftResponse;
import com.cj.cms.dto.UpdateSitePageDraftRequest;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SitePageVersion;
import com.cj.cms.entity.SiteRedirect;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SitePageVersionMapper;
import com.cj.cms.mapper.SiteRedirectMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 站点页面草稿编辑、多页面路径绑定、手动发布及访客域名解析服务（Q1、Q6、Q7、Q30、Q32、Q34、Q44、Q46、Q48、Q49、Q58）。
 */
@Service
public class SitePagePublishService {

    private static final Logger log = LoggerFactory.getLogger(SitePagePublishService.class);
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final Set<String> VALID_DEVICES = Set.of("desktop", "tablet", "mobile");
    private static final Set<String> VALID_ASPECT_RATIOS = Set.of("auto", "16/9", "4/3", "1/1", "3/4");
    private static final Pattern SCRIPT_BLOCK_PATTERN = Pattern.compile("(?is)<script[^>]*>.*?</script>");
    private static final Pattern DANGEROUS_TAG_PATTERN = Pattern.compile("(?is)</?(script|iframe|object|embed|style)[^>]*>");
    private static final Pattern EVENT_HANDLER_PATTERN = Pattern.compile("(?i)\\bon[a-z]{2,}\\s*=");

    private final SiteMapper siteMapper;
    private final SiteCustomDomainMapper siteCustomDomainMapper;
    private final SitePageMapper sitePageMapper;
    private final SitePageVersionMapper sitePageVersionMapper;
    private final SiteRedirectMapper siteRedirectMapper;
    private final ProductPublishService productPublishService;
    private final WorkspaceArticleService workspaceArticleService;
    private final SiteFormService siteFormService;
    private final SiteSharedBlockService siteSharedBlockService;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SitePagePublishService(
            SiteMapper siteMapper,
            SiteCustomDomainMapper siteCustomDomainMapper,
            SitePageMapper sitePageMapper,
            SitePageVersionMapper sitePageVersionMapper,
            SiteRedirectMapper siteRedirectMapper,
            ProductPublishService productPublishService,
            WorkspaceArticleService workspaceArticleService,
            SiteFormService siteFormService,
            SiteSharedBlockService siteSharedBlockService,
            SiteCacheRevalidationService siteCacheRevalidationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteCustomDomainMapper = siteCustomDomainMapper;
        this.sitePageMapper = sitePageMapper;
        this.sitePageVersionMapper = sitePageVersionMapper;
        this.siteRedirectMapper = siteRedirectMapper;
        this.productPublishService = productPublishService;
        this.workspaceArticleService = workspaceArticleService;
        this.siteFormService = siteFormService;
        this.siteSharedBlockService = siteSharedBlockService;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 在指定站点下新建自定义页面（Issue #26、#27），校验同站点页面路径与重定向源路径唯一性。
     */
    public SitePageDraftResponse createPage(Long siteId, CreateSitePageRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        String normalizedTitle = request.getTitle().trim();
        String normalizedPath = validateEditablePagePath(request.getPath());
        String initialBlocks = (request.getDraftBlocksJson() == null || request.getDraftBlocksJson().isBlank())
                ? buildDefaultPageBlocksJson(normalizedTitle)
                : validateAndNormalizeBlocksJson(request.getDraftBlocksJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            ensurePathAvailableForPage(site.getId(), normalizedPath, null);

            List<SitePage> existingPages = sitePageMapper.selectList(
                    new LambdaQueryWrapper<SitePage>()
                            .eq(SitePage::getSiteId, site.getId())
                            .orderByDesc(SitePage::getSortOrder)
            );
            int nextSortOrder = existingPages.isEmpty()
                    ? 1
                    : (existingPages.get(0).getSortOrder() == null ? 0 : existingPages.get(0).getSortOrder()) + 1;

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SitePage page = new SitePage();
            page.setWorkspaceId(workspaceId);
            page.setSiteId(site.getId());
            page.setPageKey(buildUniquePageKey(site.getId(), normalizedPath));
            page.setTitle(normalizedTitle);
            page.setPath(normalizedPath);
            page.setIsHome(0);
            page.setDraftBlocksJson(initialBlocks);
            page.setPublishedBlocksJson(null);
            page.setPublishStatus("DRAFT");
            page.setPublishedVersionNo(0);
            page.setDraftVersion(0);
            page.setLastPublishedTime(null);
            page.setSortOrder(nextSortOrder);
            page.setCreateUserId(principal.userId());
            page.setUpdateUserId(principal.userId());
            page.setCreateTime(now);
            page.setUpdateTime(now);
            page.setIsDeleted(0);
            sitePageMapper.insert(page);

            log.info("新建站点页面成功: workspaceId={}, siteId={}, pageId={}, path={}",
                    workspaceId, site.getId(), page.getId(), normalizedPath);
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_CREATE",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("path", normalizedPath, "title", normalizedTitle)
            );
            return toDraftResponse(site, page);
        });
    }

    /**
     * 修改非首页的页面路径，拒绝同站点重复路径及与重定向源路径冲突（Issue #27）。
     */
    public SitePageDraftResponse updatePagePath(
            Long siteId,
            Long pageId,
            String rawPath,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String normalizedPath = validateEditablePagePath(rawPath);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }
            if ((page.getIsHome() != null && page.getIsHome() == 1) || "/".equals(page.getPath())) {
                throw BusinessException.badRequest("首页路径固定为 /，不可修改");
            }
            if (normalizedPath.equals(page.getPath())) {
                return toDraftResponse(site, page);
            }
            ensurePathAvailableForPage(site.getId(), normalizedPath, page.getId());

            String oldPath = page.getPath();
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            page.setPath(normalizedPath);
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);

            log.info("页面路径更新成功: workspaceId={}, siteId={}, pageId={}, oldPath={}, newPath={}",
                    workspaceId, site.getId(), page.getId(), oldPath, normalizedPath);
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_PATH_UPDATE",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("oldPath", oldPath, "newPath", normalizedPath)
            );
            return toDraftResponse(site, page);
        });
    }

    /**
     * 逻辑删除非首页页面（Issue #26）。
     */
    public void deletePage(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }
            if ((page.getIsHome() != null && page.getIsHome() == 1) || "/".equals(page.getPath())) {
                throw BusinessException.badRequest("首页不可删除");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);
            sitePageMapper.deleteById(page.getId());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_DELETE",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("path", page.getPath(), "title", page.getTitle())
            );
        });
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
     * 保存页面草稿，仅更新草稿标题与区块配置，不改变访客线上可见的已发布版本（Q6、Q34）。
     * 传入 {@code expectedDraftVersion} 时执行乐观锁校验，阻止旧窗口或延迟请求覆盖较新草稿（#24）。
     */
    public SitePageDraftResponse updatePageDraft(
            Long siteId,
            Long pageId,
            UpdateSitePageDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String normalizedTitle = sanitizePlainText(request.getTitle().trim());
        if (normalizedTitle.isBlank()) {
            throw BusinessException.badRequest("页面标题不能为空");
        }
        String normalizedBlocksJson = validateAndNormalizeBlocksJson(request.getDraftBlocksJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }
            int currentDraftVersion = page.getDraftVersion() == null ? 0 : page.getDraftVersion();
            if (request.getExpectedDraftVersion() != null
                    && !request.getExpectedDraftVersion().equals(currentDraftVersion)) {
                throw BusinessException.conflict(
                        "检测到更新的草稿版本（当前 v" + currentDraftVersion + "），已阻止旧内容覆盖，请先加载最新版本"
                );
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            page.setTitle(normalizedTitle);
            page.setDraftBlocksJson(normalizedBlocksJson);
            page.setDraftVersion(currentDraftVersion + 1);
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);
            auditLogService.recordIfImpersonating(
                    principal,
                    "PAGE_DRAFT_UPDATE",
                    site.getId(),
                    "SITE_PAGE",
                    String.valueOf(page.getId()),
                    Map.of("path", page.getPath(), "title", normalizedTitle, "draftVersion", page.getDraftVersion())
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
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "PAGE_PUBLISH", List.of(page.getPath(), "/")
            );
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

        Site site = findPublicSiteByHost(host);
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
        response.setFeaturedArticles(workspaceArticleService.listPublishedArticleItems(site.getId()));
        response.setContactForm(siteFormService.findPublishedPublicForm(
                site.getId(), SiteFormService.DEFAULT_CONTACT_FORM_KEY
        ));
        SiteSharedBlockService.ResolvedSharedSlots sharedSlots =
                siteSharedBlockService.resolvePublicSharedSlots(site.getId(), page.getId());
        response.setSharedHeaderJson(sharedSlots.headerJson());
        response.setSharedHeaderHidden(sharedSlots.headerHidden());
        response.setSharedFooterJson(sharedSlots.footerJson());
        response.setSharedFooterHidden(sharedSlots.footerHidden());

        // #63 主域与非主域跳转、#64 SEO 与社交入口、#65 按站点 Google Tag（绝不串站）
        SiteCustomDomain primaryDomain = siteCustomDomainMapper.selectOne(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getSiteId, site.getId())
                        .eq(SiteCustomDomain::getOwnershipVerified, 1)
                        .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                        .eq(SiteCustomDomain::getIsPrimary, 1)
                        .last("LIMIT 1")
        );
        String canonicalHost = primaryDomain != null ? primaryDomain.getDomainName() : host;
        if (primaryDomain != null && !primaryDomain.getDomainName().equals(host)) {
            SiteCustomDomain matchedSecondary = siteCustomDomainMapper.selectOne(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getSiteId, site.getId())
                            .eq(SiteCustomDomain::getDomainName, host)
                            .last("LIMIT 1")
            );
            if (matchedSecondary != null && matchedSecondary.getRedirectToPrimary() != null && matchedSecondary.getRedirectToPrimary() == 1) {
                response.setPrimaryRedirectHost(primaryDomain.getDomainName());
            }
        }
        String pageTitle = response.getTitle();
        String suffix = site.getSeoTitleSuffix() == null ? "" : site.getSeoTitleSuffix().trim();
        response.setSeoTitle(suffix.isEmpty() ? pageTitle + " | " + site.getName() : pageTitle + " | " + suffix);
        response.setSeoDescription(site.getSeoDefaultDescription() == null || site.getSeoDefaultDescription().isBlank()
                ? site.getName() + " - " + pageTitle : site.getSeoDefaultDescription());
        response.setCanonicalUrl("https://" + canonicalHost + ("/".equals(path) ? "" : path));
        response.setSocialLinksJson(site.getSocialLinksJson());
        if (site.getGoogleTagEnabled() != null && site.getGoogleTagEnabled() == 1
                && site.getGoogleTagId() != null && !site.getGoogleTagId().isBlank()) {
            response.setGoogleTagId(site.getGoogleTagId());
        }
        return response;
    }

    /**
     * 按测试域名或已验证的自定义域名查找站点（换绑后自动指向新站点，绝不串站，#63）。
     */
    public Site findPublicSiteByHost(String normalizedHost) {
        Site byTest = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, normalizedHost)
                        .last("LIMIT 1")
        );
        if (byTest != null) {
            return byTest;
        }
        SiteCustomDomain custom = siteCustomDomainMapper.selectOne(
                new LambdaQueryWrapper<SiteCustomDomain>()
                        .eq(SiteCustomDomain::getDomainName, normalizedHost)
                        .eq(SiteCustomDomain::getOwnershipVerified, 1)
                        .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                        .last("LIMIT 1")
        );
        if (custom == null) {
            return null;
        }
        return siteMapper.selectById(custom.getSiteId());
    }

    /**
     * 供 Caddy On-Demand TLS 回调校验：允许已存在且服务正常的测试域名或已验证自定义域名签发 HTTPS 证书（Q51、Q58、#63）。
     */
    public boolean isDomainAllowedForTls(String rawDomain) {
        String host = normalizeHost(rawDomain);
        if (host.isEmpty()) {
            return false;
        }
        Site site = findPublicSiteByHost(host);
        return site != null && site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC));
    }

    private void ensurePathAvailableForPage(Long siteId, String normalizedPath, Long excludePageId) {
        LambdaQueryWrapper<SitePage> pageQuery = new LambdaQueryWrapper<SitePage>()
                .eq(SitePage::getSiteId, siteId)
                .eq(SitePage::getPath, normalizedPath);
        if (excludePageId != null) {
            pageQuery.ne(SitePage::getId, excludePageId);
        }
        Long existingPageCount = sitePageMapper.selectCount(pageQuery);
        if (existingPageCount != null && existingPageCount > 0L) {
            throw BusinessException.conflict("当前站点已存在相同路径的页面：" + normalizedPath);
        }

        Long existingRedirectCount = siteRedirectMapper.selectCount(
                new LambdaQueryWrapper<SiteRedirect>()
                        .eq(SiteRedirect::getSiteId, siteId)
                        .eq(SiteRedirect::getSourcePath, normalizedPath)
        );
        if (existingRedirectCount != null && existingRedirectCount > 0L) {
            throw BusinessException.conflict("该路径已被重定向规则占用，请先调整重定向：" + normalizedPath);
        }
    }

    private String validateEditablePagePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw BusinessException.badRequest("请输入有效的页面路径");
        }
        String trimmed = rawPath.trim();
        if (trimmed.contains(" ") || trimmed.contains("\t") || trimmed.contains("\n") || trimmed.contains("?")) {
            throw BusinessException.badRequest("页面路径不能包含空格或查询参数");
        }
        String normalized = normalizePath(trimmed);
        if ("/".equals(normalized)) {
            throw BusinessException.badRequest("根路径 / 保留给站点首页，请使用其他路径");
        }
        if (normalized.startsWith("/api/") || normalized.equals("/api") || normalized.startsWith("/_next")) {
            throw BusinessException.badRequest("路径不能使用系统保留前缀：" + normalized);
        }
        return normalized;
    }

    private String buildUniquePageKey(Long siteId, String normalizedPath) {
        String base = normalizedPath.replaceFirst("^/+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "page";
        }
        if (base.length() > 48) {
            base = base.substring(0, 48);
        }
        String candidate = base;
        for (int i = 0; i < 10; i++) {
            Long exists = sitePageMapper.selectCount(
                    new LambdaQueryWrapper<SitePage>()
                            .eq(SitePage::getSiteId, siteId)
                            .eq(SitePage::getPageKey, candidate)
            );
            if (exists == null || exists == 0L) {
                return candidate;
            }
            candidate = base + "-" + UUID.randomUUID().toString().substring(0, 4);
        }
        return "page-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String buildDefaultPageBlocksJson(String title) {
        try {
            ArrayNode arr = objectMapper.createArrayNode();
            ObjectNode hero = objectMapper.createObjectNode();
            hero.put("id", "hero-" + UUID.randomUUID().toString().substring(0, 6));
            hero.put("type", "hero-banner");
            ObjectNode props = objectMapper.createObjectNode();
            props.put("headline", title);
            props.put("subheadline", "Edit sections in the visual canvas and publish when ready.");
            props.put("ctaText", "Request Quote");
            props.put("ctaHref", "/contact");
            hero.set("props", props);
            arr.add(hero);
            return objectMapper.writeValueAsString(arr);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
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

    /**
     * 校验、清洗区块配置（#23 防脚本注入、#25 校验三端独立样式结构）。
     */
    public String validateAndNormalizeBlocksJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw BusinessException.badRequest("区块配置不能为空");
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isArray()) {
                throw BusinessException.badRequest("区块配置必须为 JSON 数组");
            }
            ArrayNode normalized = objectMapper.createArrayNode();
            for (JsonNode block : root) {
                if (!block.isObject()
                        || !block.path("id").isTextual() || block.path("id").asText().isBlank()
                        || !block.path("type").isTextual() || block.path("type").asText().isBlank()) {
                    throw BusinessException.badRequest("每个区块必须包含非空的 id 与 type 字段");
                }
                ObjectNode cleanBlock = objectMapper.createObjectNode();
                cleanBlock.put("id", sanitizeIdentifier(block.path("id").asText()));
                cleanBlock.put("type", sanitizeIdentifier(block.path("type").asText()));

                if (block.has("props") && !block.get("props").isNull()) {
                    if (!block.get("props").isObject()) {
                        throw BusinessException.badRequest("区块 props 必须为 JSON 对象");
                    }
                    cleanBlock.set("props", sanitizePropsObject((ObjectNode) block.get("props")));
                } else {
                    cleanBlock.set("props", objectMapper.createObjectNode());
                }

                if (block.has("styles") && !block.get("styles").isNull()) {
                    if (!block.get("styles").isObject()) {
                        throw BusinessException.badRequest("区块 styles 必须为 JSON 对象");
                    }
                    ObjectNode cleanStyles = sanitizeStylesObject((ObjectNode) block.get("styles"));
                    if (!cleanStyles.isEmpty()) {
                        cleanBlock.set("styles", cleanStyles);
                    }
                }
                normalized.add(cleanBlock);
            }
            return objectMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("区块配置 JSON 格式无效");
        }
    }

    private ObjectNode sanitizePropsObject(ObjectNode source) {
        ObjectNode out = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            out.set(key, sanitizePropNode(key, value));
        }
        return out;
    }

    private JsonNode sanitizePropNode(String key, JsonNode node) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isTextual()) {
            String cleaned = sanitizePlainText(node.asText());
            String lowerKey = key == null ? "" : key.toLowerCase(Locale.ROOT);
            if (lowerKey.contains("href") || lowerKey.contains("url") || lowerKey.contains("link")
                    || lowerKey.contains("src") || lowerKey.contains("action")) {
                cleaned = sanitizeUrlValue(cleaned);
            }
            return objectMapper.getNodeFactory().textNode(cleaned);
        }
        if (node.isArray()) {
            ArrayNode arr = objectMapper.createArrayNode();
            for (JsonNode child : node) {
                arr.add(sanitizePropNode(key, child));
            }
            return arr;
        }
        if (node.isObject()) {
            return sanitizePropsObject((ObjectNode) node);
        }
        return node;
    }

    private ObjectNode sanitizeStylesObject(ObjectNode stylesNode) {
        ObjectNode cleanStyles = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> devices = stylesNode.fields();
        while (devices.hasNext()) {
            Map.Entry<String, JsonNode> devEntry = devices.next();
            String device = devEntry.getKey();
            if (!VALID_DEVICES.contains(device)) {
                throw BusinessException.badRequest("不支持的设备断点配置：" + device);
            }
            JsonNode devNode = devEntry.getValue();
            if (devNode == null || devNode.isNull()) {
                continue;
            }
            if (!devNode.isObject()) {
                throw BusinessException.badRequest("设备样式配置必须为 JSON 对象：" + device);
            }
            ObjectNode cleanDev = objectMapper.createObjectNode();
            if (devNode.has("fontSize") && devNode.get("fontSize").isNumber()) {
                int fs = Math.max(12, Math.min(84, devNode.get("fontSize").asInt()));
                cleanDev.put("fontSize", fs);
            }
            if (devNode.has("paddingY") && devNode.get("paddingY").isNumber()) {
                int py = Math.max(0, Math.min(180, devNode.get("paddingY").asInt()));
                cleanDev.put("paddingY", py);
            }
            if (devNode.has("columns") && devNode.get("columns").isNumber()) {
                int cols = Math.max(1, Math.min(4, devNode.get("columns").asInt()));
                cleanDev.put("columns", cols);
            }
            if (devNode.has("aspectRatio") && devNode.get("aspectRatio").isTextual()) {
                String ar = devNode.get("aspectRatio").asText().trim();
                if (VALID_ASPECT_RATIOS.contains(ar)) {
                    cleanDev.put("aspectRatio", ar);
                }
            }
            if (devNode.has("hidden") && devNode.get("hidden").isBoolean()) {
                cleanDev.put("hidden", devNode.get("hidden").asBoolean());
            }
            if (!cleanDev.isEmpty()) {
                cleanStyles.set(device, cleanDev);
            }
        }
        return cleanStyles;
    }

    private String sanitizeIdentifier(String raw) {
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9_\\-]", "");
        if (cleaned.isEmpty()) {
            throw BusinessException.badRequest("区块标识仅允许字母、数字、下划线或短横线");
        }
        return cleaned;
    }

    /**
     * 去除输入文本中的脚本标签与内联事件片段，防止自定义脚本执行（#23）。
     */
    public static String sanitizePlainText(String raw) {
        if (raw == null) {
            return "";
        }
        String withoutScript = SCRIPT_BLOCK_PATTERN.matcher(raw).replaceAll("");
        String withoutTags = DANGEROUS_TAG_PATTERN.matcher(withoutScript).replaceAll("");
        return EVENT_HANDLER_PATTERN.matcher(withoutTags).replaceAll("");
    }

    /**
     * 过滤危险协议链接，禁止 javascript:/vbscript:/data:text/html（#23）。
     */
    public static String sanitizeUrlValue(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT).replaceAll("[\\s\\u0000-\\u001f]+", "");
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/html")) {
            return "#";
        }
        return trimmed;
    }

    public static String normalizeHost(String rawHost) {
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

    public static String normalizePath(String rawPath) {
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
        resp.setDraftVersion(page.getDraftVersion() == null ? 0 : page.getDraftVersion());
        resp.setDraftBlocksJson(page.getDraftBlocksJson());
        resp.setLastPublishedTime(page.getLastPublishedTime());
        resp.setUpdateTime(page.getUpdateTime());
        return resp;
    }
}
