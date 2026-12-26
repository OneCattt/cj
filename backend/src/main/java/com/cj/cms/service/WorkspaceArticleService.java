package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ArticleDetailResponse;
import com.cj.cms.dto.ArticleSummaryResponse;
import com.cj.cms.dto.CreateProductCategoryRequest;
import com.cj.cms.dto.ProductCategoryResponse;
import com.cj.cms.dto.PublicArticleDetailResponse;
import com.cj.cms.dto.PublicArticleListResponse;
import com.cj.cms.dto.PublishArticleResponse;
import com.cj.cms.dto.SaveArticleDraftRequest;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteArticleCategory;
import com.cj.cms.entity.SiteArticleVersion;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteArticleCategoryMapper;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteArticleVersionMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 站点文章分类、草稿编辑、独立发布与访客公开阅读服务（Issue #22 · Q11、Q42、Q44、Q48、Q49）。
 * 1. 草稿与已发布快照严格隔离；
 * 2. 独立发布文章绝不触碰首页草稿或其他未发布草稿；
 * 3. 文章引用的封面与正文素材受工作空间引用保护，移除引用前不可误删。
 */
@Service
public class WorkspaceArticleService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceArticleService.class);
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final Pattern SCRIPT_TAG_PATTERN = Pattern.compile("(?is)<script[^>]*>.*?</script>");

    private final SiteMapper siteMapper;
    private final SiteArticleMapper articleMapper;
    private final SiteArticleCategoryMapper categoryMapper;
    private final SiteArticleVersionMapper versionMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final ProductPublishService productPublishService;
    private final PublicMediaRefIndexService publicMediaRefIndexService;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceArticleService(
            SiteMapper siteMapper,
            SiteArticleMapper articleMapper,
            SiteArticleCategoryMapper categoryMapper,
            SiteArticleVersionMapper versionMapper,
            MediaAssetMapper mediaAssetMapper,
            ProductPublishService productPublishService,
            PublicMediaRefIndexService publicMediaRefIndexService,
            SiteCacheRevalidationService siteCacheRevalidationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.articleMapper = articleMapper;
        this.categoryMapper = categoryMapper;
        this.versionMapper = versionMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.productPublishService = productPublishService;
        this.publicMediaRefIndexService = publicMediaRefIndexService;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询站点文章分类列表（含 0 篇文章的空分类）。
     */
    public List<ProductCategoryResponse> listCategories(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteArticleCategory> cats = categoryMapper.selectList(
                new LambdaQueryWrapper<SiteArticleCategory>()
                        .eq(SiteArticleCategory::getWorkspaceId, workspaceId)
                        .eq(SiteArticleCategory::getSiteId, site.getId())
                        .orderByAsc(SiteArticleCategory::getSortOrder)
                        .orderByAsc(SiteArticleCategory::getId)
        );
        List<SiteArticle> articles = articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getWorkspaceId, workspaceId)
                        .eq(SiteArticle::getSiteId, site.getId())
        );
        Map<String, Long> countByLower = articles.stream()
                .filter(a -> a.getCategoryName() != null && !a.getCategoryName().isBlank())
                .collect(Collectors.groupingBy(
                        a -> a.getCategoryName().trim().toLowerCase(Locale.ROOT),
                        Collectors.counting()
                ));
        return cats.stream().map(c -> {
            ProductCategoryResponse resp = new ProductCategoryResponse();
            resp.setId(String.valueOf(c.getId()));
            resp.setName(c.getName());
            resp.setSlug(c.getSlug());
            resp.setSortOrder(c.getSortOrder() == null ? 0 : c.getSortOrder());
            resp.setProductCount(countByLower.getOrDefault(c.getName().trim().toLowerCase(Locale.ROOT), 0L));
            return resp;
        }).toList();
    }

    /**
     * 新增文章分类（同站点同 slug 幂等复用）。
     */
    public ProductCategoryResponse createCategory(
            Long siteId,
            CreateProductCategoryRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = request.getName().trim();
        int sortOrder = request.getSortOrder() == null ? 0 : request.getSortOrder();
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteArticleCategory cat = ensureCategoryExists(workspaceId, site.getId(), name, sortOrder, principal.userId());
            ProductCategoryResponse resp = new ProductCategoryResponse();
            resp.setId(String.valueOf(cat.getId()));
            resp.setName(cat.getName());
            resp.setSlug(cat.getSlug());
            resp.setSortOrder(cat.getSortOrder() == null ? 0 : cat.getSortOrder());
            resp.setProductCount(0L);
            return resp;
        });
    }

    /**
     * 查询站点下文章草稿列表。
     */
    public List<ArticleSummaryResponse> listArticles(
            Long siteId,
            String category,
            String keyword,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteArticle> articles = articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getWorkspaceId, workspaceId)
                        .eq(SiteArticle::getSiteId, site.getId())
                        .orderByDesc(SiteArticle::getUpdateTime)
                        .orderByDesc(SiteArticle::getId)
        );
        String catFilter = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String kwFilter = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return articles.stream().filter(a -> {
            if (!catFilter.isEmpty()) {
                String c = a.getCategoryName() == null ? "" : a.getCategoryName().trim().toLowerCase(Locale.ROOT);
                if (!c.equals(catFilter) && !WorkspaceProductService.slugify(c).equals(catFilter)) {
                    return false;
                }
            }
            if (!kwFilter.isEmpty()) {
                String hay = ((a.getTitle() == null ? "" : a.getTitle()) + " "
                        + (a.getSummary() == null ? "" : a.getSummary())).toLowerCase(Locale.ROOT);
                if (!hay.contains(kwFilter)) {
                    return false;
                }
            }
            return true;
        }).map(this::toSummary).toList();
    }

    /**
     * 获取文章草稿详情。
     */
    public ArticleDetailResponse getArticleDetail(Long siteId, Long articleId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SiteArticle article = findOwnedArticle(articleId, site.getId(), workspaceId);
        return toDetail(site, article, false);
    }

    /**
     * 新建文章草稿（不对外公开，支持跨站复用工作空间共享素材）。
     */
    public ArticleDetailResponse createArticleDraft(
            Long siteId,
            SaveArticleDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String title = request.getTitle().trim();
        String summary = request.getSummary() == null ? "" : request.getSummary().trim();
        String categoryName = request.getCategoryName() == null ? "" : request.getCategoryName().trim();
        List<String> tags = normalizeTags(request.getTags());
        String bodyContent = sanitizeBody(request.getBodyContent());
        String requestKey = (request.getRequestKey() == null || request.getRequestKey().isBlank())
                ? null : request.getRequestKey().trim();

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            if (requestKey != null) {
                SiteArticle existing = articleMapper.selectOne(
                        new LambdaQueryWrapper<SiteArticle>()
                                .eq(SiteArticle::getWorkspaceId, workspaceId)
                                .eq(SiteArticle::getSiteId, site.getId())
                                .eq(SiteArticle::getCreateRequestKey, requestKey)
                                .last("LIMIT 1")
                );
                if (existing != null) {
                    return toDetail(site, existing, false);
                }
            }

            Long coverId = verifyOwnedMedia(request.getCoverImageAssetId(), workspaceId);
            List<Long> bodyMediaIds = verifyOwnedMediaList(request.getBodyMediaAssetIds(), workspaceId);

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            String slug = generateUniqueSlug(site.getId(), title);

            SiteArticle article = new SiteArticle();
            article.setWorkspaceId(workspaceId);
            article.setSiteId(site.getId());
            article.setSlug(slug);
            article.setTitle(title);
            article.setSummary(summary);
            article.setCategoryName(categoryName);
            article.setTagsJson(writeJson(tags));
            article.setCoverImageAssetId(coverId);
            article.setBodyContent(bodyContent);
            article.setBodyMediaAssetIdsJson(writeJson(bodyMediaIds.stream().map(String::valueOf).toList()));
            article.setPublishStatus(STATUS_DRAFT);
            article.setPublishedVersionNo(0);
            article.setPublishedSnapshotJson(null);
            article.setLastPublishedTime(null);
            article.setCreateRequestKey(requestKey);
            article.setVersion(0);
            article.setCreateUserId(principal.userId());
            article.setUpdateUserId(principal.userId());
            article.setCreateTime(now);
            article.setUpdateTime(now);
            article.setIsDeleted(0);
            articleMapper.insert(article);

            if (!categoryName.isEmpty()) {
                ensureCategoryExists(workspaceId, site.getId(), categoryName, 0, principal.userId());
            }

            auditLogService.recordIfImpersonating(
                    principal, "ARTICLE_CREATE", site.getId(), "SITE_ARTICLE", String.valueOf(article.getId()),
                    Map.of("title", title, "slug", slug)
            );
            return toDetail(site, article, true);
        });
    }

    /**
     * 更新文章草稿（不影响线上已发布文章快照）。
     */
    public ArticleDetailResponse updateArticleDraft(
            Long siteId,
            Long articleId,
            SaveArticleDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String title = request.getTitle().trim();
        String summary = request.getSummary() == null ? "" : request.getSummary().trim();
        String categoryName = request.getCategoryName() == null ? "" : request.getCategoryName().trim();
        List<String> tags = normalizeTags(request.getTags());
        String bodyContent = sanitizeBody(request.getBodyContent());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteArticle article = articleMapper.selectOwnedForUpdate(articleId, site.getId(), workspaceId);
            if (article == null) {
                throw BusinessException.notFound("文章不存在或无权访问");
            }
            int currentVer = article.getVersion() == null ? 0 : article.getVersion();
            if (request.getExpectedVersion() != null && !request.getExpectedVersion().equals(currentVer)) {
                throw BusinessException.conflict("该文章草稿已被更新，请刷新后重试");
            }

            Long coverId = verifyOwnedMedia(request.getCoverImageAssetId(), workspaceId);
            List<Long> bodyMediaIds = verifyOwnedMediaList(request.getBodyMediaAssetIds(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            article.setTitle(title);
            article.setSummary(summary);
            article.setCategoryName(categoryName);
            article.setTagsJson(writeJson(tags));
            article.setCoverImageAssetId(coverId);
            article.setBodyContent(bodyContent);
            article.setBodyMediaAssetIdsJson(writeJson(bodyMediaIds.stream().map(String::valueOf).toList()));
            article.setVersion(currentVer + 1);
            article.setUpdateUserId(principal.userId());
            article.setUpdateTime(now);
            articleMapper.updateById(article);

            if (!categoryName.isEmpty()) {
                ensureCategoryExists(workspaceId, site.getId(), categoryName, 0, principal.userId());
            }

            auditLogService.recordIfImpersonating(
                    principal, "ARTICLE_UPDATE", site.getId(), "SITE_ARTICLE", String.valueOf(article.getId()),
                    Map.of("title", title, "version", article.getVersion())
            );
            return toDetail(site, article, false);
        });
    }

    /**
     * 逻辑删除未发布的文章草稿（解除其对素材的引用后，素材方可安全删除）。
     */
    public void deleteArticleDraft(Long siteId, Long articleId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteArticle article = articleMapper.selectOwnedForUpdate(articleId, site.getId(), workspaceId);
            if (article == null) {
                throw BusinessException.notFound("文章不存在或无权访问");
            }
            if (STATUS_PUBLISHED.equals(article.getPublishStatus())) {
                throw BusinessException.conflict("已发布文章请先下架后再删除");
            }
            article.setUpdateUserId(principal.userId());
            article.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            articleMapper.updateById(article);
            articleMapper.deleteById(article.getId());
        });
    }

    /**
     * 独立发布单篇文章：绝不触碰首页草稿或其他未发布内容（Issue #22 · Q11）。
     */
    public PublishArticleResponse publishArticle(Long siteId, Long articleId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteArticle article = articleMapper.selectOwnedForUpdate(articleId, site.getId(), workspaceId);
            if (article == null) {
                throw BusinessException.notFound("文章不存在或无权访问");
            }
            String title = article.getTitle() == null ? "" : article.getTitle().trim();
            if (title.isEmpty()) {
                throw BusinessException.badRequest("文章标题不能为空，无法发布");
            }

            Long coverId = verifyOwnedMedia(article.getCoverImageAssetId(), workspaceId);
            List<String> bodyMediaIdStrs = readStringList(article.getBodyMediaAssetIdsJson());
            List<Long> bodyMediaIds = new ArrayList<>();
            for (String s : bodyMediaIdStrs) {
                bodyMediaIds.add(verifyOwnedMedia(Long.parseLong(s), workspaceId));
            }
            List<String> tags = readStringList(article.getTagsJson());
            String summary = article.getSummary() == null ? "" : article.getSummary().trim();
            String categoryName = article.getCategoryName() == null ? "" : article.getCategoryName().trim();
            String body = sanitizeBody(article.getBodyContent());

            PublishedArticleSnapshot snapshot = new PublishedArticleSnapshot(
                    article.getSlug(),
                    title,
                    summary,
                    categoryName,
                    tags,
                    coverId == null ? null : String.valueOf(coverId),
                    body,
                    bodyMediaIds.stream().map(String::valueOf).toList()
            );
            String snapshotJson = writeJson(snapshot);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVersion = (article.getPublishedVersionNo() == null ? 0 : article.getPublishedVersionNo()) + 1;

            SiteArticleVersion ver = new SiteArticleVersion();
            ver.setWorkspaceId(workspaceId);
            ver.setSiteId(site.getId());
            ver.setArticleId(article.getId());
            ver.setVersionNo(nextVersion);
            ver.setSlugSnapshot(article.getSlug());
            ver.setTitleSnapshot(title);
            ver.setSummarySnapshot(summary);
            ver.setCategoryNameSnapshot(categoryName);
            ver.setTagsSnapshotJson(writeJson(tags));
            ver.setCoverImageAssetId(coverId);
            ver.setBodySnapshot(body);
            ver.setPublisherId(principal.userId());
            ver.setCreateUserId(principal.userId());
            ver.setUpdateUserId(principal.userId());
            ver.setCreateTime(now);
            ver.setUpdateTime(now);
            ver.setIsDeleted(0);
            versionMapper.insert(ver);

            article.setPublishStatus(STATUS_PUBLISHED);
            article.setPublishedVersionNo(nextVersion);
            article.setPublishedSnapshotJson(snapshotJson);
            article.setLastPublishedTime(now);
            article.setUpdateUserId(principal.userId());
            article.setUpdateTime(now);
            articleMapper.updateById(article);

            // 标记文章关联的封面与正文素材为公开并同步引用索引（#75）
            markMediaPublic(coverId, principal.userId(), now);
            for (Long mediaId : bodyMediaIds) {
                markMediaPublic(mediaId, principal.userId(), now);
            }
            publicMediaRefIndexService.syncArticleFromEntity(article, principal.userId());

            if (!STATUS_PUBLISHED.equals(site.getPublishStatus())) {
                site.setPublishStatus(STATUS_PUBLISHED);
                site.setUpdateUserId(principal.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);
            }

            log.info("文章单独发布成功: workspaceId={}, siteId={}, articleId={}, slug={}, versionNo={}",
                    workspaceId, site.getId(), article.getId(), article.getSlug(), nextVersion);
            auditLogService.recordIfImpersonating(
                    principal, "ARTICLE_PUBLISH", site.getId(), "SITE_ARTICLE", String.valueOf(article.getId()),
                    Map.of("slug", article.getSlug(), "versionNo", nextVersion)
            );

            PublishArticleResponse resp = new PublishArticleResponse();
            resp.setArticleId(String.valueOf(article.getId()));
            resp.setSiteId(String.valueOf(site.getId()));
            resp.setSlug(article.getSlug());
            resp.setTestDomain(site.getTestDomain());
            resp.setPublicPath("/articles/" + article.getSlug());
            resp.setPublishedVersionNo(nextVersion);
            resp.setPublishedTime(now);
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "ARTICLE_PUBLISH",
                    List.of("/articles/" + article.getSlug(), "/articles", "/")
            );
            return resp;
        });
    }

    /**
     * 供公开页面区块渲染读取当前站点已发布文章摘要（无文章时返回空列表不抛 404，Issue #39）。
     */
    public List<PublicArticleListResponse.ArticleItem> listPublishedArticleItems(Long siteId) {
        return articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, siteId)
                        .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
                        .isNotNull(SiteArticle::getPublishedSnapshotJson)
                        .orderByDesc(SiteArticle::getLastPublishedTime)
                        .orderByDesc(SiteArticle::getId)
        ).stream().map(this::toPublicListItem).filter(item -> item != null).limit(12).toList();
    }

    /**
     * 访客端公开文章列表解析（严格仅返回已发布快照，支持分类/标签/分页筛选，Issue #22）。
     */
    public PublicArticleListResponse resolvePublicArticles(
            String rawHost,
            String category,
            String tag,
            int page,
            int pageSize
    ) {
        Site site = findActivePublicSite(rawHost);
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String catFilter = category == null ? "" : category.trim();
        String tagFilter = tag == null ? "" : tag.trim();

        List<SiteArticle> publishedEntities = articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, site.getId())
                        .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
                        .isNotNull(SiteArticle::getPublishedSnapshotJson)
                        .orderByDesc(SiteArticle::getLastPublishedTime)
                        .orderByDesc(SiteArticle::getId)
        );

        List<PublicArticleListResponse.ArticleItem> allItems = publishedEntities.stream()
                .map(this::toPublicListItem)
                .filter(item -> item != null)
                .toList();

        List<SiteArticleCategory> managedCats = categoryMapper.selectList(
                new LambdaQueryWrapper<SiteArticleCategory>()
                        .eq(SiteArticleCategory::getSiteId, site.getId())
                        .orderByAsc(SiteArticleCategory::getSortOrder)
                        .orderByAsc(SiteArticleCategory::getId)
        );
        if (allItems.isEmpty() && managedCats.isEmpty()) {
            throw BusinessException.notFound("当前站点尚未发布任何文章");
        }

        Map<String, Long> countByCat = allItems.stream()
                .filter(i -> i.getCategoryName() != null && !i.getCategoryName().isBlank())
                .collect(Collectors.groupingBy(
                        i -> i.getCategoryName().trim().toLowerCase(Locale.ROOT),
                        Collectors.counting()
                ));
        Map<String, ProductCategoryResponse> catMap = new LinkedHashMap<>();
        for (SiteArticleCategory mc : managedCats) {
            String lower = mc.getName().trim().toLowerCase(Locale.ROOT);
            ProductCategoryResponse dto = new ProductCategoryResponse();
            dto.setId(String.valueOf(mc.getId()));
            dto.setName(mc.getName());
            dto.setSlug(mc.getSlug());
            dto.setSortOrder(mc.getSortOrder() == null ? 0 : mc.getSortOrder());
            dto.setProductCount(countByCat.getOrDefault(lower, 0L));
            catMap.putIfAbsent(lower, dto);
        }
        for (PublicArticleListResponse.ArticleItem item : allItems) {
            if (item.getCategoryName() == null || item.getCategoryName().isBlank()) continue;
            String lower = item.getCategoryName().trim().toLowerCase(Locale.ROOT);
            catMap.computeIfAbsent(lower, k -> {
                ProductCategoryResponse dto = new ProductCategoryResponse();
                dto.setName(item.getCategoryName().trim());
                dto.setSlug(WorkspaceProductService.slugify(item.getCategoryName()));
                dto.setSortOrder(999);
                dto.setProductCount(countByCat.getOrDefault(lower, 0L));
                return dto;
            });
        }

        LinkedHashSet<String> availableTags = new LinkedHashSet<>();
        for (PublicArticleListResponse.ArticleItem item : allItems) {
            if (item.getTags() != null) availableTags.addAll(item.getTags());
        }

        String catLower = catFilter.toLowerCase(Locale.ROOT);
        String tagLower = tagFilter.toLowerCase(Locale.ROOT);
        List<PublicArticleListResponse.ArticleItem> filtered = allItems.stream().filter(item -> {
            if (!catLower.isEmpty()) {
                String c = item.getCategoryName() == null ? "" : item.getCategoryName().trim().toLowerCase(Locale.ROOT);
                if (!c.equals(catLower) && !WorkspaceProductService.slugify(c).equals(catLower)) {
                    return false;
                }
            }
            if (!tagLower.isEmpty()) {
                boolean has = item.getTags() != null && item.getTags().stream()
                        .anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(tagLower));
                if (!has) return false;
            }
            return true;
        }).toList();

        int from = Math.min((safePage - 1) * safeSize, filtered.size());
        int to = Math.min(from + safeSize, filtered.size());

        PublicArticleListResponse resp = new PublicArticleListResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setHost(normalizeHost(rawHost));
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setThemeConfigJson(site.getThemeConfigJson());
        resp.setSiteBrandJson(site.getBrandPublishedJson());
        resp.setNavPages(productPublishService.buildPublicNavPages(site.getId(), false));
        resp.setPage(safePage);
        resp.setPageSize(safeSize);
        resp.setTotal(filtered.size());
        resp.setActiveCategory(catFilter);
        resp.setActiveTag(tagFilter);
        resp.setCategories(new ArrayList<>(catMap.values()));
        resp.setAvailableTags(new ArrayList<>(availableTags));
        resp.setArticles(filtered.subList(from, to));
        return resp;
    }

    /**
     * 访客端公开文章详情解析（草稿文章返回 404，严格来自已发布快照，Issue #22）。
     */
    public PublicArticleDetailResponse resolvePublicArticleDetail(String rawHost, String rawSlug) {
        Site site = findActivePublicSite(rawHost);
        String slug = rawSlug == null ? "" : rawSlug.trim();
        if (slug.isEmpty()) {
            throw BusinessException.notFound("文章不存在或尚未发布");
        }
        SiteArticle article = articleMapper.selectOne(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, site.getId())
                        .eq(SiteArticle::getSlug, slug)
                        .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
                        .last("LIMIT 1")
        );
        if (article == null || article.getPublishedSnapshotJson() == null) {
            throw BusinessException.notFound("文章不存在或尚未发布");
        }
        PublishedArticleSnapshot snap = readSnapshot(article.getPublishedSnapshotJson());
        if (snap == null) {
            throw BusinessException.notFound("文章发布快照无效");
        }

        PublicArticleDetailResponse resp = new PublicArticleDetailResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setHost(normalizeHost(rawHost));
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setThemeConfigJson(site.getThemeConfigJson());
        resp.setSiteBrandJson(site.getBrandPublishedJson());
        resp.setNavPages(productPublishService.buildPublicNavPages(site.getId(), false));
        resp.setArticleId(String.valueOf(article.getId()));
        resp.setSlug(snap.slug());
        resp.setTitle(snap.title());
        resp.setSummary(snap.summary() == null ? "" : snap.summary());
        resp.setCategoryName(snap.categoryName() == null ? "" : snap.categoryName());
        resp.setTags(snap.tags() == null ? List.of() : snap.tags());
        resp.setCoverImageUrl(snap.coverImageAssetId() == null ? null : ProductPublishService.buildPublicMediaUrl(snap.coverImageAssetId()));
        resp.setBodyContent(snap.bodyContent() == null ? "" : snap.bodyContent());
        resp.setBodyImageUrls(snap.bodyMediaAssetIds() == null
                ? List.of()
                : snap.bodyMediaAssetIds().stream().map(ProductPublishService::buildPublicMediaUrl).toList());
        resp.setPublishedVersionNo(article.getPublishedVersionNo() == null ? 1 : article.getPublishedVersionNo());
        resp.setLastPublishedTime(article.getLastPublishedTime());
        return resp;
    }

    private SiteArticleCategory ensureCategoryExists(
            Long workspaceId,
            Long siteId,
            String rawName,
            int sortOrder,
            Long operatorId
    ) {
        String name = rawName == null ? "" : rawName.trim();
        String slug = WorkspaceProductService.slugify(name);
        SiteArticleCategory existing = categoryMapper.selectOne(
                new LambdaQueryWrapper<SiteArticleCategory>()
                        .eq(SiteArticleCategory::getSiteId, siteId)
                        .eq(SiteArticleCategory::getSlug, slug)
                        .last("LIMIT 1")
        );
        if (existing != null) return existing;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SiteArticleCategory cat = new SiteArticleCategory();
        cat.setWorkspaceId(workspaceId);
        cat.setSiteId(siteId);
        cat.setName(name);
        cat.setSlug(slug);
        cat.setSortOrder(sortOrder);
        cat.setCreateUserId(operatorId);
        cat.setUpdateUserId(operatorId);
        cat.setCreateTime(now);
        cat.setUpdateTime(now);
        cat.setIsDeleted(0);
        categoryMapper.insert(cat);
        return cat;
    }

    private Long verifyOwnedMedia(Long assetId, Long workspaceId) {
        if (assetId == null) return null;
        MediaAsset asset = mediaAssetMapper.selectOne(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getId, assetId)
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (asset == null) {
            throw BusinessException.badRequest("引用的图片素材不存在或不属于当前工作空间");
        }
        return asset.getId();
    }

    private List<Long> verifyOwnedMediaList(List<Long> rawIds, Long workspaceId) {
        if (rawIds == null || rawIds.isEmpty()) return List.of();
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        for (Long id : rawIds) {
            if (id != null) {
                unique.add(verifyOwnedMedia(id, workspaceId));
            }
        }
        return new ArrayList<>(unique);
    }

    private void markMediaPublic(Long assetId, Long operatorId, LocalDateTime now) {
        if (assetId == null) return;
        MediaAsset update = new MediaAsset();
        update.setId(assetId);
        update.setIsPublic(1);
        update.setUpdateUserId(operatorId);
        update.setUpdateTime(now);
        mediaAssetMapper.updateById(update);
    }

    private ArticleSummaryResponse toSummary(SiteArticle a) {
        ArticleSummaryResponse dto = new ArticleSummaryResponse();
        dto.setId(String.valueOf(a.getId()));
        dto.setSiteId(String.valueOf(a.getSiteId()));
        dto.setSlug(a.getSlug());
        dto.setTitle(a.getTitle());
        dto.setSummary(a.getSummary() == null ? "" : a.getSummary());
        dto.setCategoryName(a.getCategoryName() == null ? "" : a.getCategoryName());
        dto.setTags(readStringList(a.getTagsJson()));
        if (a.getCoverImageAssetId() != null) {
            dto.setCoverImageAssetId(String.valueOf(a.getCoverImageAssetId()));
            dto.setCoverImageContentPath(WorkspaceMediaService.buildPrivateContentPath(a.getCoverImageAssetId()));
        }
        dto.setPublishStatus(a.getPublishStatus());
        dto.setPublishedVersionNo(a.getPublishedVersionNo() == null ? 0 : a.getPublishedVersionNo());
        dto.setVersion(a.getVersion() == null ? 0 : a.getVersion());
        dto.setLastPublishedTime(a.getLastPublishedTime());
        dto.setUpdateTime(a.getUpdateTime());
        return dto;
    }

    private ArticleDetailResponse toDetail(Site site, SiteArticle a, boolean newlyCreated) {
        ArticleDetailResponse dto = new ArticleDetailResponse();
        dto.setId(String.valueOf(a.getId()));
        dto.setSiteId(String.valueOf(site.getId()));
        dto.setSiteName(site.getName());
        dto.setTestDomain(site.getTestDomain());
        dto.setSlug(a.getSlug());
        dto.setTitle(a.getTitle());
        dto.setSummary(a.getSummary() == null ? "" : a.getSummary());
        dto.setCategoryName(a.getCategoryName() == null ? "" : a.getCategoryName());
        dto.setTags(readStringList(a.getTagsJson()));
        if (a.getCoverImageAssetId() != null) {
            dto.setCoverImageAssetId(String.valueOf(a.getCoverImageAssetId()));
            dto.setCoverImageContentPath(WorkspaceMediaService.buildPrivateContentPath(a.getCoverImageAssetId()));
        }
        dto.setBodyContent(a.getBodyContent() == null ? "" : a.getBodyContent());
        dto.setBodyMediaAssetIds(readStringList(a.getBodyMediaAssetIdsJson()));
        dto.setPublishStatus(a.getPublishStatus());
        dto.setPublishedVersionNo(a.getPublishedVersionNo() == null ? 0 : a.getPublishedVersionNo());
        dto.setVersion(a.getVersion() == null ? 0 : a.getVersion());
        dto.setNewlyCreated(newlyCreated);
        dto.setLastPublishedTime(a.getLastPublishedTime());
        dto.setUpdateTime(a.getUpdateTime());
        return dto;
    }

    private PublicArticleListResponse.ArticleItem toPublicListItem(SiteArticle a) {
        PublishedArticleSnapshot snap = readSnapshot(a.getPublishedSnapshotJson());
        if (snap == null) return null;
        PublicArticleListResponse.ArticleItem item = new PublicArticleListResponse.ArticleItem();
        item.setId(String.valueOf(a.getId()));
        item.setSlug(snap.slug());
        item.setTitle(snap.title());
        item.setSummary(snap.summary() == null ? "" : snap.summary());
        item.setCategoryName(snap.categoryName() == null ? "" : snap.categoryName());
        item.setTags(snap.tags() == null ? List.of() : snap.tags());
        if (snap.coverImageAssetId() != null && !snap.coverImageAssetId().isBlank()) {
            item.setCoverImageUrl(ProductPublishService.buildPublicMediaUrl(snap.coverImageAssetId()));
        }
        item.setPublishedVersionNo(a.getPublishedVersionNo() == null ? 1 : a.getPublishedVersionNo());
        item.setLastPublishedTime(a.getLastPublishedTime());
        return item;
    }

    private Site findActivePublicSite(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            throw BusinessException.notFound("未指定有效的访问域名");
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }
        return site;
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

    private SiteArticle findOwnedArticle(Long articleId, Long siteId, Long workspaceId) {
        SiteArticle article = articleMapper.selectOne(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getId, articleId)
                        .eq(SiteArticle::getSiteId, siteId)
                        .eq(SiteArticle::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (article == null) {
            throw BusinessException.notFound("文章不存在或无权访问");
        }
        return article;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private String sanitizeBody(String raw) {
        if (raw == null) return "";
        return SCRIPT_TAG_PATTERN.matcher(raw).replaceAll("").trim();
    }

    private List<String> normalizeTags(List<String> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String s : raw) {
            if (s != null && !s.trim().isEmpty()) {
                String t = s.trim();
                set.add(t.length() > 64 ? t.substring(0, 64) : t);
            }
        }
        return new ArrayList<>(set);
    }

    private String generateUniqueSlug(Long siteId, String title) {
        String base = title.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) base = "article";
        if (base.length() > 48) base = base.substring(0, 48).replaceAll("-+$", "");
        String candidate = base;
        for (int i = 0; i < 5; i++) {
            Long exists = articleMapper.selectCount(
                    new LambdaQueryWrapper<SiteArticle>()
                            .eq(SiteArticle::getSiteId, siteId)
                            .eq(SiteArticle::getSlug, candidate)
            );
            if (exists == null || exists == 0L) return candidate;
            candidate = base + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        return "art-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String normalizeHost(String rawHost) {
        if (rawHost == null) return "";
        String trimmed = rawHost.trim().toLowerCase(Locale.ROOT);
        int commaIdx = trimmed.indexOf(',');
        if (commaIdx >= 0) trimmed = trimmed.substring(0, commaIdx).trim();
        int colonIdx = trimmed.indexOf(':');
        if (colonIdx >= 0) trimmed = trimmed.substring(0, colonIdx).trim();
        return trimmed;
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化文章数据失败", ex);
        }
    }

    private List<String> readStringList(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return List.of();
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private PublishedArticleSnapshot readSnapshot(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return null;
        try {
            return objectMapper.readValue(rawJson, PublishedArticleSnapshot.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private record PublishedArticleSnapshot(
            String slug,
            String title,
            String summary,
            String categoryName,
            List<String> tags,
            String coverImageAssetId,
            String bodyContent,
            List<String> bodyMediaAssetIds
    ) {
    }
}
