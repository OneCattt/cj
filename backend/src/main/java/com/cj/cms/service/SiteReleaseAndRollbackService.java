package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ContentVersionItemResponse;
import com.cj.cms.dto.ProductReferenceCheckResponse;
import com.cj.cms.dto.PublishWholeSiteRequest;
import com.cj.cms.dto.RollbackVersionRequest;
import com.cj.cms.dto.SafeUnpublishProductRequest;
import com.cj.cms.dto.SitePublishCheckResponse;
import com.cj.cms.dto.SiteReleaseResponse;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteArticleVersion;
import com.cj.cms.entity.SiteContactForm;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SitePageVersion;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.SiteProductVersion;
import com.cj.cms.entity.SiteReleaseSnapshot;
import com.cj.cms.entity.SiteSharedBlock;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteArticleVersionMapper;
import com.cj.cms.mapper.SiteContactFormMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SitePageVersionMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.mapper.SiteProductVersionMapper;
import com.cj.cms.mapper.SiteReleaseSnapshotMapper;
import com.cj.cms.mapper.SiteSharedBlockMapper;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 整站联合发布与依赖检查（#28）、单项与整站版本回退（#29）、安全下架被引用产品（#30）核心服务（Q11、Q16、Q17、Q26）。
 */
@Service
public class SiteReleaseAndRollbackService {

    private static final Logger log = LoggerFactory.getLogger(SiteReleaseAndRollbackService.class);
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_DRAFT = "DRAFT";

    private final SiteMapper siteMapper;
    private final SitePageMapper sitePageMapper;
    private final SitePageVersionMapper pageVersionMapper;
    private final SiteProductMapper productMapper;
    private final SiteProductVersionMapper productVersionMapper;
    private final SiteArticleMapper articleMapper;
    private final SiteArticleVersionMapper articleVersionMapper;
    private final SiteContactFormMapper formMapper;
    private final SiteSharedBlockMapper sharedBlockMapper;
    private final SiteReleaseSnapshotMapper releaseSnapshotMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final SitePagePublishService pagePublishService;
    private final ProductPublishService productPublishService;
    private final WorkspaceArticleService articleService;
    private final SiteFormService formService;
    private final PublicMediaRefIndexService publicMediaRefIndexService;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteReleaseAndRollbackService(
            SiteMapper siteMapper,
            SitePageMapper sitePageMapper,
            SitePageVersionMapper pageVersionMapper,
            SiteProductMapper productMapper,
            SiteProductVersionMapper productVersionMapper,
            SiteArticleMapper articleMapper,
            SiteArticleVersionMapper articleVersionMapper,
            SiteContactFormMapper formMapper,
            SiteSharedBlockMapper sharedBlockMapper,
            SiteReleaseSnapshotMapper releaseSnapshotMapper,
            MediaAssetMapper mediaAssetMapper,
            SitePagePublishService pagePublishService,
            ProductPublishService productPublishService,
            WorkspaceArticleService articleService,
            SiteFormService formService,
            PublicMediaRefIndexService publicMediaRefIndexService,
            SiteCacheRevalidationService siteCacheRevalidationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.sitePageMapper = sitePageMapper;
        this.pageVersionMapper = pageVersionMapper;
        this.productMapper = productMapper;
        this.productVersionMapper = productVersionMapper;
        this.articleMapper = articleMapper;
        this.articleVersionMapper = articleVersionMapper;
        this.formMapper = formMapper;
        this.sharedBlockMapper = sharedBlockMapper;
        this.releaseSnapshotMapper = releaseSnapshotMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.pagePublishService = pagePublishService;
        this.productPublishService = productPublishService;
        this.articleService = articleService;
        this.formService = formService;
        this.publicMediaRefIndexService = publicMediaRefIndexService;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    // ==================== Issue #28：整站发布前检查与联合原子发布 ====================

    /**
     * 只读检查整站待发布变更与页面引用的未上线依赖（取消发布不做任何改动）。
     */
    public SitePublishCheckResponse previewSitePublish(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);

        List<SitePage> pages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .orderByAsc(SitePage::getSortOrder)
        );
        List<SiteProduct> products = productMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, site.getId())
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
        );
        List<SiteArticle> articles = articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, site.getId())
                        .eq(SiteArticle::getWorkspaceId, workspaceId)
        );
        List<SiteSharedBlock> sharedBlocks = sharedBlockMapper.selectList(
                new LambdaQueryWrapper<SiteSharedBlock>()
                        .eq(SiteSharedBlock::getSiteId, site.getId())
                        .eq(SiteSharedBlock::getWorkspaceId, workspaceId)
        );
        List<SiteContactForm> forms = formMapper.selectList(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getSiteId, site.getId())
                        .eq(SiteContactForm::getWorkspaceId, workspaceId)
        );

        List<SitePublishCheckResponse.PendingItem> pendingPages = new ArrayList<>();
        for (SitePage p : pages) {
            if (isPagePending(p)) {
                pendingPages.add(toPending("PAGE", String.valueOf(p.getId()), p.getTitle(), p.getPath(), p.getPublishStatus(), p.getUpdateTime()));
            }
        }
        List<SitePublishCheckResponse.PendingItem> pendingProducts = new ArrayList<>();
        Map<String, SiteProduct> productById = new HashMap<>();
        Map<String, SiteProduct> productBySlug = new HashMap<>();
        for (SiteProduct pr : products) {
            productById.put(String.valueOf(pr.getId()), pr);
            if (pr.getSlug() != null) productBySlug.put(pr.getSlug(), pr);
            if (isProductPending(pr)) {
                pendingProducts.add(toPending("PRODUCT", String.valueOf(pr.getId()), pr.getName(), "/products/" + pr.getSlug(), pr.getPublishStatus(), pr.getUpdateTime()));
            }
        }
        List<SitePublishCheckResponse.PendingItem> pendingArticles = new ArrayList<>();
        Map<String, SiteArticle> articleById = new HashMap<>();
        Map<String, SiteArticle> articleBySlug = new HashMap<>();
        for (SiteArticle ar : articles) {
            articleById.put(String.valueOf(ar.getId()), ar);
            if (ar.getSlug() != null) articleBySlug.put(ar.getSlug(), ar);
            if (isArticlePending(ar)) {
                pendingArticles.add(toPending("ARTICLE", String.valueOf(ar.getId()), ar.getTitle(), "/articles/" + ar.getSlug(), ar.getPublishStatus(), ar.getUpdateTime()));
            }
        }
        List<SitePublishCheckResponse.PendingItem> pendingShared = new ArrayList<>();
        for (SiteSharedBlock sb : sharedBlocks) {
            if (!STATUS_PUBLISHED.equals(sb.getPublishStatus()) || !Objects.equals(sb.getDraftConfigJson(), sb.getPublishedConfigJson())) {
                pendingShared.add(toPending("SHARED_BLOCK", String.valueOf(sb.getId()), sb.getName(), sb.getSlotKey(), sb.getPublishStatus(), sb.getUpdateTime()));
            }
        }
        List<SitePublishCheckResponse.PendingItem> pendingForms = new ArrayList<>();
        for (SiteContactForm fm : forms) {
            if (!STATUS_PUBLISHED.equals(fm.getPublishStatus()) || !Objects.equals(fm.getDraftFieldsJson(), fm.getPublishedFieldsJson())) {
                pendingForms.add(toPending("FORM", String.valueOf(fm.getId()), fm.getName(), fm.getFormKey(), fm.getPublishStatus(), fm.getUpdateTime()));
            }
        }
        boolean pendingBrand = site.getBrandDraftJson() != null && !site.getBrandDraftJson().isBlank()
                && !Objects.equals(site.getBrandDraftJson(), site.getBrandPublishedJson());

        List<SitePublishCheckResponse.DependencyItem> deps = scanUnpublishedDependencies(
                pages, productById, productBySlug, articleById, articleBySlug, sharedBlocks, forms
        );

        SitePublishCheckResponse resp = new SitePublishCheckResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setPendingPages(pendingPages);
        resp.setPendingProducts(pendingProducts);
        resp.setPendingArticles(pendingArticles);
        resp.setPendingSharedBlocks(pendingShared);
        resp.setPendingForms(pendingForms);
        resp.setPendingBrand(pendingBrand);
        resp.setUnpublishedDependencies(deps);
        resp.setTotalPendingCount(
                pendingPages.size() + pendingProducts.size() + pendingArticles.size()
                        + pendingShared.size() + pendingForms.size() + (pendingBrand ? 1 : 0)
        );
        resp.setLatestReleaseNo(findLatestReleaseNo(site.getId()));
        return resp;
    }

    /**
     * 执行整站原子发布：在单事务内一并发布页面及未上线依赖并写入整站快照；任一失败整体回滚，线上全部保持原版（#28）。
     */
    public SiteReleaseResponse publishWholeSite(
            Long siteId,
            PublishWholeSiteRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        boolean includeDeps = request == null || request.isIncludeDependencies();
        String note = (request == null || request.getReleaseNote() == null) ? "" : request.getReleaseNote().trim();

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);

            SitePublishCheckResponse check = previewSitePublish(siteId, principal);
            for (SitePublishCheckResponse.DependencyItem dep : check.getUnpublishedDependencies()) {
                if (dep.isBlocking()) {
                    throw BusinessException.badRequest("存在阻断发布的问题：" + dep.getReason());
                }
                if (!includeDeps) {
                    throw BusinessException.conflict("存在未上线的依赖「" + dep.getTitle() + "」，请确认联合发布");
                }
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            // 1. 发布未上线/变更的依赖：产品、文章、联系表单、公共区块、站点品牌
            if (includeDeps) {
                for (SitePublishCheckResponse.PendingItem item : check.getPendingProducts()) {
                    productPublishService.publishProduct(siteId, Long.parseLong(item.getEntityId()), principal);
                }
                for (SitePublishCheckResponse.PendingItem item : check.getPendingArticles()) {
                    articleService.publishArticle(siteId, Long.parseLong(item.getEntityId()), principal);
                }
                for (SitePublishCheckResponse.PendingItem item : check.getPendingForms()) {
                    formService.publishForm(siteId, Long.parseLong(item.getEntityId()), principal);
                }
                List<SiteSharedBlock> sharedBlocks = sharedBlockMapper.selectList(
                        new LambdaQueryWrapper<SiteSharedBlock>()
                                .eq(SiteSharedBlock::getSiteId, site.getId())
                                .eq(SiteSharedBlock::getWorkspaceId, workspaceId)
                );
                for (SiteSharedBlock sb : sharedBlocks) {
                    if (!STATUS_PUBLISHED.equals(sb.getPublishStatus())
                            || !Objects.equals(sb.getDraftConfigJson(), sb.getPublishedConfigJson())) {
                        sb.setPublishedConfigJson(sb.getDraftConfigJson());
                        sb.setPublishStatus(STATUS_PUBLISHED);
                        sb.setPublishedVersionNo((sb.getPublishedVersionNo() == null ? 0 : sb.getPublishedVersionNo()) + 1);
                        sb.setLastPublishedTime(now);
                        sb.setUpdateUserId(principal.userId());
                        sb.setUpdateTime(now);
                        sharedBlockMapper.updateById(sb);
                    }
                }
                if (check.isPendingBrand()) {
                    site.setBrandPublishedJson(site.getBrandDraftJson());
                }
            }

            // 2. 发布所有待发布页面
            for (SitePublishCheckResponse.PendingItem item : check.getPendingPages()) {
                pagePublishService.publishPage(siteId, Long.parseLong(item.getEntityId()), principal);
            }

            // 3. 更新站点主发布状态并保存整站发布快照（用于整站回退 #29）
            Site freshSite = findOwnedSite(siteId, workspaceId);
            if (check.isPendingBrand() && includeDeps) {
                freshSite.setBrandPublishedJson(freshSite.getBrandDraftJson());
            }
            freshSite.setPublishStatus(STATUS_PUBLISHED);
            freshSite.setUpdateUserId(principal.userId());
            freshSite.setUpdateTime(now);
            siteMapper.updateById(freshSite);

            SiteReleaseSnapshot snapshot = captureReleaseSnapshot(
                    freshSite, workspaceId, principal.userId(),
                    note.isEmpty() ? "整站联合发布" : note, now
            );
            releaseSnapshotMapper.insert(snapshot);

            log.info("整站联合发布成功: workspaceId={}, siteId={}, releaseNo={}",
                    workspaceId, site.getId(), snapshot.getReleaseNo());
            auditLogService.recordIfImpersonating(
                    principal, "SITE_RELEASE_PUBLISH", site.getId(), "SITE_RELEASE",
                    String.valueOf(snapshot.getId()), Map.of("releaseNo", snapshot.getReleaseNo())
            );
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "WHOLE_SITE_PUBLISH", List.of("/", "/products", "/articles")
            );
            return toReleaseResponse(snapshot);
        });
    }

    // ==================== Issue #29：单项与整站版本回退 ====================

    public List<ContentVersionItemResponse> listPageVersions(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        int currentOnline = STATUS_PUBLISHED.equals(page.getPublishStatus()) && page.getPublishedVersionNo() != null
                ? page.getPublishedVersionNo() : -1;
        return pageVersionMapper.selectList(
                new LambdaQueryWrapper<SitePageVersion>()
                        .eq(SitePageVersion::getSiteId, site.getId())
                        .eq(SitePageVersion::getPageId, page.getId())
                        .orderByDesc(SitePageVersion::getVersionNo)
        ).stream().map(v -> {
            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(v.getId()));
            dto.setVersionNo(v.getVersionNo());
            dto.setTitle(v.getTitleSnapshot());
            dto.setPathOrSlug(v.getPathSnapshot());
            dto.setCurrentOnline(v.getVersionNo() == currentOnline);
            dto.setCreateTime(v.getCreateTime());
            return dto;
        }).toList();
    }

    public ContentVersionItemResponse rollbackPage(
            Long siteId,
            Long pageId,
            RollbackVersionRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = sitePageMapper.selectOwnedForUpdate(pageId, site.getId(), workspaceId);
            if (page == null) {
                throw BusinessException.notFound("页面不存在或无权访问");
            }
            SitePageVersion target = pageVersionMapper.selectOne(
                    new LambdaQueryWrapper<SitePageVersion>()
                            .eq(SitePageVersion::getSiteId, site.getId())
                            .eq(SitePageVersion::getPageId, page.getId())
                            .eq(SitePageVersion::getVersionNo, request.getVersionNo())
                            .last("LIMIT 1")
            );
            if (target == null) {
                throw BusinessException.notFound("目标页面版本不存在：v" + request.getVersionNo());
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            page.setPublishedTitle(target.getTitleSnapshot());
            page.setPublishedBlocksJson(target.getBlocksSnapshotJson());
            page.setPublishStatus(STATUS_PUBLISHED);
            page.setPublishedVersionNo(target.getVersionNo());
            page.setLastPublishedTime(now);
            if (request.isSyncDraft()) {
                page.setTitle(target.getTitleSnapshot());
                page.setDraftBlocksJson(target.getBlocksSnapshotJson());
                page.setDraftVersion((page.getDraftVersion() == null ? 0 : page.getDraftVersion()) + 1);
            }
            page.setUpdateUserId(principal.userId());
            page.setUpdateTime(now);
            sitePageMapper.updateById(page);

            auditLogService.recordIfImpersonating(
                    principal, "PAGE_ROLLBACK", site.getId(), "SITE_PAGE",
                    String.valueOf(page.getId()), Map.of("targetVersionNo", target.getVersionNo())
            );

            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(target.getId()));
            dto.setVersionNo(target.getVersionNo());
            dto.setTitle(target.getTitleSnapshot());
            dto.setPathOrSlug(target.getPathSnapshot());
            dto.setCurrentOnline(true);
            dto.setCreateTime(target.getCreateTime());
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "PAGE_ROLLBACK", List.of(target.getPathSnapshot(), "/")
            );
            return dto;
        });
    }

    public List<ContentVersionItemResponse> listProductVersions(Long siteId, Long productId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SiteProduct product = findOwnedProduct(productId, site.getId(), workspaceId);
        int currentOnline = STATUS_PUBLISHED.equals(product.getPublishStatus()) && product.getPublishedVersionNo() != null
                ? product.getPublishedVersionNo() : -1;
        return productVersionMapper.selectList(
                new LambdaQueryWrapper<SiteProductVersion>()
                        .eq(SiteProductVersion::getSiteId, site.getId())
                        .eq(SiteProductVersion::getProductId, product.getId())
                        .orderByDesc(SiteProductVersion::getVersionNo)
        ).stream().map(v -> {
            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(v.getId()));
            dto.setVersionNo(v.getVersionNo());
            dto.setTitle(v.getNameSnapshot());
            dto.setPathOrSlug(v.getSlugSnapshot());
            dto.setCurrentOnline(v.getVersionNo() == currentOnline);
            dto.setCreateTime(v.getCreateTime());
            return dto;
        }).toList();
    }

    public ContentVersionItemResponse rollbackProduct(
            Long siteId,
            Long productId,
            RollbackVersionRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProduct product = productMapper.selectOwnedForUpdate(productId, site.getId(), workspaceId);
            if (product == null) {
                throw BusinessException.notFound("产品不存在或无权访问");
            }
            SiteProductVersion target = productVersionMapper.selectOne(
                    new LambdaQueryWrapper<SiteProductVersion>()
                            .eq(SiteProductVersion::getSiteId, site.getId())
                            .eq(SiteProductVersion::getProductId, product.getId())
                            .eq(SiteProductVersion::getVersionNo, request.getVersionNo())
                            .last("LIMIT 1")
            );
            if (target == null) {
                throw BusinessException.notFound("目标产品版本不存在：v" + request.getVersionNo());
            }

            String snapshotJson = rebuildProductSnapshotJson(target);
            ensureProductSnapshotMediaPublic(target.getImagesSnapshotJson(), principal.userId());

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            product.setPublishStatus(STATUS_PUBLISHED);
            product.setPublishedVersionNo(target.getVersionNo());
            product.setPublishedSnapshotJson(snapshotJson);
            productPublishService.applyPublishedProjectionFromSnapshotJson(product, snapshotJson);
            product.setLastPublishedTime(now);
            if (request.isSyncDraft()) {
                product.setName(target.getNameSnapshot());
                product.setModelNo(target.getModelNoSnapshot() == null ? "" : target.getModelNoSnapshot());
                product.setDescription(target.getDescriptionSnapshot() == null ? "" : target.getDescriptionSnapshot());
                product.setCategoryName(target.getCategoryNameSnapshot() == null ? "" : target.getCategoryNameSnapshot());
                product.setTagsJson(target.getTagsSnapshotJson() == null ? "[]" : target.getTagsSnapshotJson());
                product.setSpecsJson(target.getSpecsSnapshotJson() == null ? "[]" : target.getSpecsSnapshotJson());
                product.setImagesJson(extractAssetIdListJson(target.getImagesSnapshotJson()));
                product.setVersion((product.getVersion() == null ? 0 : product.getVersion()) + 1);
            }
            product.setUpdateUserId(principal.userId());
            product.setUpdateTime(now);
            productMapper.updateById(product);
            publicMediaRefIndexService.syncProductFromEntity(product, principal.userId());
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "PRODUCT_ROLLBACK",
                    List.of("/products/" + product.getSlug(), "/products", "/")
            );

            auditLogService.recordIfImpersonating(
                    principal, "PRODUCT_ROLLBACK", site.getId(), "SITE_PRODUCT",
                    String.valueOf(product.getId()), Map.of("targetVersionNo", target.getVersionNo())
            );

            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(target.getId()));
            dto.setVersionNo(target.getVersionNo());
            dto.setTitle(target.getNameSnapshot());
            dto.setPathOrSlug(target.getSlugSnapshot());
            dto.setCurrentOnline(true);
            dto.setCreateTime(target.getCreateTime());
            return dto;
        });
    }

    public List<ContentVersionItemResponse> listArticleVersions(Long siteId, Long articleId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SiteArticle article = findOwnedArticle(articleId, site.getId(), workspaceId);
        int currentOnline = STATUS_PUBLISHED.equals(article.getPublishStatus()) && article.getPublishedVersionNo() != null
                ? article.getPublishedVersionNo() : -1;
        return articleVersionMapper.selectList(
                new LambdaQueryWrapper<SiteArticleVersion>()
                        .eq(SiteArticleVersion::getSiteId, site.getId())
                        .eq(SiteArticleVersion::getArticleId, article.getId())
                        .orderByDesc(SiteArticleVersion::getVersionNo)
        ).stream().map(v -> {
            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(v.getId()));
            dto.setVersionNo(v.getVersionNo());
            dto.setTitle(v.getTitleSnapshot());
            dto.setPathOrSlug(v.getSlugSnapshot());
            dto.setCurrentOnline(v.getVersionNo() == currentOnline);
            dto.setCreateTime(v.getCreateTime());
            return dto;
        }).toList();
    }

    public ContentVersionItemResponse rollbackArticle(
            Long siteId,
            Long articleId,
            RollbackVersionRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteArticle article = articleMapper.selectOwnedForUpdate(articleId, site.getId(), workspaceId);
            if (article == null) {
                throw BusinessException.notFound("文章不存在或无权访问");
            }
            SiteArticleVersion target = articleVersionMapper.selectOne(
                    new LambdaQueryWrapper<SiteArticleVersion>()
                            .eq(SiteArticleVersion::getSiteId, site.getId())
                            .eq(SiteArticleVersion::getArticleId, article.getId())
                            .eq(SiteArticleVersion::getVersionNo, request.getVersionNo())
                            .last("LIMIT 1")
            );
            if (target == null) {
                throw BusinessException.notFound("目标文章版本不存在：v" + request.getVersionNo());
            }

            String snapshotJson = rebuildArticleSnapshotJson(target, article.getBodyMediaAssetIdsJson());
            if (target.getCoverImageAssetId() != null) {
                markAssetPublic(target.getCoverImageAssetId(), principal.userId());
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            article.setPublishStatus(STATUS_PUBLISHED);
            article.setPublishedVersionNo(target.getVersionNo());
            article.setPublishedSnapshotJson(snapshotJson);
            article.setLastPublishedTime(now);
            if (request.isSyncDraft()) {
                article.setTitle(target.getTitleSnapshot());
                article.setSummary(target.getSummarySnapshot() == null ? "" : target.getSummarySnapshot());
                article.setCategoryName(target.getCategoryNameSnapshot() == null ? "" : target.getCategoryNameSnapshot());
                article.setTagsJson(target.getTagsSnapshotJson() == null ? "[]" : target.getTagsSnapshotJson());
                article.setCoverImageAssetId(target.getCoverImageAssetId());
                article.setBodyContent(target.getBodySnapshot() == null ? "" : target.getBodySnapshot());
                article.setVersion((article.getVersion() == null ? 0 : article.getVersion()) + 1);
            }
            article.setUpdateUserId(principal.userId());
            article.setUpdateTime(now);
            articleMapper.updateById(article);
            publicMediaRefIndexService.syncArticleFromEntity(article, principal.userId());
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "ARTICLE_ROLLBACK",
                    List.of("/articles/" + article.getSlug(), "/articles", "/")
            );

            auditLogService.recordIfImpersonating(
                    principal, "ARTICLE_ROLLBACK", site.getId(), "SITE_ARTICLE",
                    String.valueOf(article.getId()), Map.of("targetVersionNo", target.getVersionNo())
            );

            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(target.getId()));
            dto.setVersionNo(target.getVersionNo());
            dto.setTitle(target.getTitleSnapshot());
            dto.setPathOrSlug(target.getSlugSnapshot());
            dto.setCurrentOnline(true);
            dto.setCreateTime(target.getCreateTime());
            return dto;
        });
    }

    public List<SiteReleaseResponse> listSiteReleases(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        return releaseSnapshotMapper.selectList(
                new LambdaQueryWrapper<SiteReleaseSnapshot>()
                        .eq(SiteReleaseSnapshot::getSiteId, site.getId())
                        .eq(SiteReleaseSnapshot::getWorkspaceId, workspaceId)
                        .orderByDesc(SiteReleaseSnapshot::getReleaseNo)
        ).stream().map(this::toReleaseResponse).toList();
    }

    /**
     * 整站回退至指定整站发布快照（仅恢复站点内容与主题，绝不修改询盘、统计、积分或账号，#29）。
     */
    public SiteReleaseResponse rollbackWholeSite(Long siteId, int targetReleaseNo, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteReleaseSnapshot target = releaseSnapshotMapper.selectOne(
                    new LambdaQueryWrapper<SiteReleaseSnapshot>()
                            .eq(SiteReleaseSnapshot::getSiteId, site.getId())
                            .eq(SiteReleaseSnapshot::getWorkspaceId, workspaceId)
                            .eq(SiteReleaseSnapshot::getReleaseNo, targetReleaseNo)
                            .last("LIMIT 1")
            );
            if (target == null) {
                throw BusinessException.notFound("整站发布版本不存在：#" + targetReleaseNo);
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            // 1. 恢复站点主题与品牌快照
            site.setThemeConfigJson(target.getThemeConfigSnapshotJson());
            site.setBrandPublishedJson(target.getBrandSnapshotJson());
            site.setPublishStatus(STATUS_PUBLISHED);
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            // 2. 恢复页面已发布快照
            Map<Long, JsonNode> snapPages = indexByLongId(target.getPagesSnapshotJson(), "pageId");
            List<SitePage> allPages = sitePageMapper.selectList(
                    new LambdaQueryWrapper<SitePage>().eq(SitePage::getSiteId, site.getId())
            );
            for (SitePage p : allPages) {
                JsonNode sp = snapPages.get(p.getId());
                if (sp != null) {
                    p.setPublishedTitle(sp.path("title").asText());
                    p.setPublishedBlocksJson(sp.path("blocksJson").asText());
                    p.setPublishedVersionNo(sp.path("versionNo").asInt(1));
                    p.setPublishStatus(STATUS_PUBLISHED);
                } else {
                    p.setPublishedTitle(null);
                    p.setPublishedBlocksJson(null);
                    p.setPublishStatus(STATUS_DRAFT);
                }
                p.setUpdateUserId(principal.userId());
                p.setUpdateTime(now);
                sitePageMapper.updateById(p);
            }

            // 3. 恢复产品已发布快照，并确保历史版本引用的图片素材保持可访问
            Map<Long, JsonNode> snapProducts = indexByLongId(target.getProductsSnapshotJson(), "productId");
            List<SiteProduct> allProducts = productMapper.selectList(
                    new LambdaQueryWrapper<SiteProduct>().eq(SiteProduct::getSiteId, site.getId())
            );
            for (SiteProduct pr : allProducts) {
                JsonNode sp = snapProducts.get(pr.getId());
                if (sp != null) {
                    String snapshotJson = sp.path("snapshotJson").asText();
                    pr.setPublishedSnapshotJson(snapshotJson);
                    pr.setPublishedVersionNo(sp.path("versionNo").asInt(1));
                    pr.setPublishStatus(STATUS_PUBLISHED);
                    productPublishService.applyPublishedProjectionFromSnapshotJson(pr, snapshotJson);
                    ensureProductSnapshotJsonImagesPublic(snapshotJson, principal.userId());
                } else {
                    pr.setPublishedSnapshotJson(null);
                    pr.setPublishStatus(STATUS_DRAFT);
                    productPublishService.clearPublishedProjection(pr);
                }
                pr.setUpdateUserId(principal.userId());
                pr.setUpdateTime(now);
                productMapper.updateById(pr);
                publicMediaRefIndexService.syncProductFromEntity(pr, principal.userId());
            }

            // 4. 恢复文章已发布快照，并确保历史封面/正文素材保持可访问
            Map<Long, JsonNode> snapArticles = indexByLongId(target.getArticlesSnapshotJson(), "articleId");
            List<SiteArticle> allArticles = articleMapper.selectList(
                    new LambdaQueryWrapper<SiteArticle>().eq(SiteArticle::getSiteId, site.getId())
            );
            for (SiteArticle ar : allArticles) {
                JsonNode sa = snapArticles.get(ar.getId());
                if (sa != null) {
                    String snapshotJson = sa.path("snapshotJson").asText();
                    ar.setPublishedSnapshotJson(snapshotJson);
                    ar.setPublishedVersionNo(sa.path("versionNo").asInt(1));
                    ar.setPublishStatus(STATUS_PUBLISHED);
                    ensureArticleSnapshotJsonMediaPublic(snapshotJson, principal.userId());
                } else {
                    ar.setPublishedSnapshotJson(null);
                    ar.setPublishStatus(STATUS_DRAFT);
                }
                ar.setUpdateUserId(principal.userId());
                ar.setUpdateTime(now);
                articleMapper.updateById(ar);
                publicMediaRefIndexService.syncArticleFromEntity(ar, principal.userId());
            }

            // 5. 恢复公共区块已发布快照
            Map<String, JsonNode> snapShared = indexByStringKey(target.getSharedBlocksSnapshotJson(), "slotKey");
            List<SiteSharedBlock> allShared = sharedBlockMapper.selectList(
                    new LambdaQueryWrapper<SiteSharedBlock>().eq(SiteSharedBlock::getSiteId, site.getId())
            );
            for (SiteSharedBlock sb : allShared) {
                JsonNode sbn = snapShared.get(sb.getSlotKey());
                if (sbn != null) {
                    sb.setPublishedConfigJson(sbn.path("configJson").asText());
                    sb.setPublishedVersionNo(sbn.path("versionNo").asInt(1));
                    sb.setPublishStatus(STATUS_PUBLISHED);
                } else {
                    sb.setPublishedConfigJson(null);
                    sb.setPublishStatus(STATUS_DRAFT);
                }
                sb.setUpdateUserId(principal.userId());
                sb.setUpdateTime(now);
                sharedBlockMapper.updateById(sb);
            }

            log.info("整站回退成功: workspaceId={}, siteId={}, targetReleaseNo={}",
                    workspaceId, site.getId(), targetReleaseNo);
            auditLogService.recordIfImpersonating(
                    principal, "SITE_RELEASE_ROLLBACK", site.getId(), "SITE_RELEASE",
                    String.valueOf(target.getId()), Map.of("targetReleaseNo", targetReleaseNo)
            );
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "WHOLE_SITE_ROLLBACK", List.of("/", "/products", "/articles")
            );
            return toReleaseResponse(target);
        });
    }

    // ==================== Issue #30：安全下架被引用产品 ====================

    /**
     * 检查产品被站点所有页面（已发布与草稿）区块引用的情况，只读不修改数据（#30）。
     */
    public ProductReferenceCheckResponse inspectProductReferences(
            Long siteId,
            Long productId,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SiteProduct product = findOwnedProduct(productId, site.getId(), workspaceId);

        List<SitePage> pages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getWorkspaceId, workspaceId)
        );
        long otherPublishedProducts = countOtherPublishedProducts(site.getId(), product.getId());

        List<ProductReferenceCheckResponse.ProductReferenceItem> refs = collectProductReferences(
                pages, product, otherPublishedProducts == 0
        );

        ProductReferenceCheckResponse resp = new ProductReferenceCheckResponse();
        resp.setProductId(String.valueOf(product.getId()));
        resp.setProductName(product.getName());
        resp.setProductSlug(product.getSlug());
        resp.setPublishStatus(product.getPublishStatus());
        resp.setReferences(refs);
        return resp;
    }

    /**
     * 确认安全下架产品：在单事务内解除所有页面区块引用（唯一商品则整块移除避免空区块）、
     * 绝不夹带其他页面未发布草稿修改，并将产品切换为下架态；任意异常整体回滚（#30）。
     */
    public ProductReferenceCheckResponse safeUnpublishProduct(
            Long siteId,
            Long productId,
            SafeUnpublishProductRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        boolean confirmed = request != null && request.isConfirmUnbindReferences();

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProduct product = productMapper.selectOwnedForUpdate(productId, site.getId(), workspaceId);
            if (product == null) {
                throw BusinessException.notFound("产品不存在或无权访问");
            }

            List<SitePage> pages = sitePageMapper.selectList(
                    new LambdaQueryWrapper<SitePage>()
                            .eq(SitePage::getSiteId, site.getId())
                            .eq(SitePage::getWorkspaceId, workspaceId)
            );
            boolean isLastPublishedProduct = countOtherPublishedProducts(site.getId(), product.getId()) == 0;
            List<ProductReferenceCheckResponse.ProductReferenceItem> refs = collectProductReferences(
                    pages, product, isLastPublishedProduct
            );

            if (!refs.isEmpty() && !confirmed) {
                throw BusinessException.conflict(
                        "该产品正被 " + refs.size() + " 处页面区块引用，请确认解除关联后再下架"
                );
            }

            int removedEmptyCount = 0;
            int updatedBlockCount = 0;
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            for (SitePage page : pages) {
                boolean pageChanged = false;
                // 1. 仅直接清洗已发布快照，绝不把草稿中的未发布修改夹带上线（#30）
                if (page.getPublishedBlocksJson() != null && !page.getPublishedBlocksJson().isBlank()) {
                    CleanBlocksResult pubResult = cleanProductFromBlocksJson(
                            page.getPublishedBlocksJson(), product, isLastPublishedProduct
                    );
                    if (pubResult.changed) {
                        page.setPublishedBlocksJson(pubResult.updatedJson);
                        removedEmptyCount += pubResult.removedEmptyBlocks;
                        updatedBlockCount += pubResult.updatedBlocks;
                        pageChanged = true;
                    }
                }
                // 2. 同步清洗草稿区块中的该产品引用
                if (page.getDraftBlocksJson() != null && !page.getDraftBlocksJson().isBlank()) {
                    CleanBlocksResult draftResult = cleanProductFromBlocksJson(
                            page.getDraftBlocksJson(), product, isLastPublishedProduct
                    );
                    if (draftResult.changed) {
                        page.setDraftBlocksJson(draftResult.updatedJson);
                        page.setDraftVersion((page.getDraftVersion() == null ? 0 : page.getDraftVersion()) + 1);
                        pageChanged = true;
                    }
                }
                if (pageChanged) {
                    page.setUpdateUserId(principal.userId());
                    page.setUpdateTime(now);
                    sitePageMapper.updateById(page);
                }
            }

            product.setPublishStatus(STATUS_DRAFT);
            product.setPublishedSnapshotJson(null);
            productPublishService.clearPublishedProjection(product);
            product.setUpdateUserId(principal.userId());
            product.setUpdateTime(now);
            productMapper.updateById(product);
            publicMediaRefIndexService.clearSourceRefs(site.getId(), PublicMediaRefIndexService.SOURCE_PRODUCT, product.getId(), principal.userId());
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "PRODUCT_UNPUBLISH",
                    List.of("/products/" + product.getSlug(), "/products", "/")
            );

            log.info("安全下架产品成功: workspaceId={}, siteId={}, productId={}, removedEmptyBlocks={}, updatedBlocks={}",
                    workspaceId, site.getId(), product.getId(), removedEmptyCount, updatedBlockCount);
            auditLogService.recordIfImpersonating(
                    principal, "PRODUCT_SAFE_UNPUBLISH", site.getId(), "SITE_PRODUCT",
                    String.valueOf(product.getId()),
                    Map.of("slug", product.getSlug(), "removedEmptyBlocks", removedEmptyCount, "updatedBlocks", updatedBlockCount)
            );

            ProductReferenceCheckResponse resp = new ProductReferenceCheckResponse();
            resp.setProductId(String.valueOf(product.getId()));
            resp.setProductName(product.getName());
            resp.setProductSlug(product.getSlug());
            resp.setPublishStatus(STATUS_DRAFT);
            resp.setReferences(refs);
            resp.setRemovedEmptyBlockCount(removedEmptyCount);
            resp.setUpdatedBlockCount(updatedBlockCount);
            return resp;
        });
    }

    // ==================== 内部辅助方法 ====================

    private record CleanBlocksResult(boolean changed, String updatedJson, int removedEmptyBlocks, int updatedBlocks) {}

    private CleanBlocksResult cleanProductFromBlocksJson(String blocksJson, SiteProduct product, boolean isLastPublishedProduct) {
        try {
            JsonNode root = objectMapper.readTree(blocksJson);
            if (!root.isArray()) {
                return new CleanBlocksResult(false, blocksJson, 0, 0);
            }
            String prodIdStr = String.valueOf(product.getId());
            String prodSlug = product.getSlug() == null ? "" : product.getSlug();
            ArrayNode out = objectMapper.createArrayNode();
            boolean changed = false;
            int removedEmpty = 0;
            int updatedBlocks = 0;

            for (JsonNode block : root) {
                if (!block.isObject()) {
                    out.add(block);
                    continue;
                }
                ObjectNode blockObj = block.deepCopy();
                String blockType = blockObj.path("type").asText("");
                ObjectNode props = blockObj.has("props") && blockObj.get("props").isObject()
                        ? (ObjectNode) blockObj.get("props")
                        : null;

                if (props != null) {
                    boolean hadExplicitList = false;
                    boolean blockModified = false;
                    int remainingExplicit = 0;

                    if (props.has("productIds") && props.get("productIds").isArray()) {
                        hadExplicitList = true;
                        ArrayNode filtered = objectMapper.createArrayNode();
                        for (JsonNode n : props.get("productIds")) {
                            if (prodIdStr.equals(n.asText())) {
                                blockModified = true;
                            } else {
                                filtered.add(n);
                            }
                        }
                        if (blockModified) {
                            props.set("productIds", filtered);
                        }
                        remainingExplicit += filtered.size();
                    }
                    if (props.has("productSlugs") && props.get("productSlugs").isArray()) {
                        hadExplicitList = true;
                        ArrayNode filtered = objectMapper.createArrayNode();
                        for (JsonNode n : props.get("productSlugs")) {
                            if (prodSlug.equals(n.asText())) {
                                blockModified = true;
                            } else {
                                filtered.add(n);
                            }
                        }
                        if (blockModified) {
                            props.set("productSlugs", filtered);
                        }
                        remainingExplicit += filtered.size();
                    }

                    boolean singleMatched = false;
                    if (props.has("featuredProductId") && prodIdStr.equals(props.get("featuredProductId").asText())) {
                        props.remove("featuredProductId");
                        singleMatched = true;
                        blockModified = true;
                    }
                    if (props.has("productSlug") && prodSlug.equals(props.get("productSlug").asText())) {
                        props.remove("productSlug");
                        singleMatched = true;
                        blockModified = true;
                    }

                    if (blockModified) {
                        changed = true;
                        // 唯一商品规则：解除后若无剩余商品，则整块移除避免留下空区块（#30）
                        if ((hadExplicitList && remainingExplicit == 0) || (singleMatched && !hadExplicitList)) {
                            removedEmpty++;
                            continue;
                        }
                        updatedBlocks++;
                        out.add(blockObj);
                        continue;
                    }
                }

                // 若区块是产品展示网格且当前下架的是站点唯一已上架产品，则移除避免空区块
                if (isLastPublishedProduct && ("product-grid".equals(blockType) || "product-catalog".equals(blockType))) {
                    changed = true;
                    removedEmpty++;
                    continue;
                }

                out.add(blockObj);
            }

            return new CleanBlocksResult(changed, changed ? objectMapper.writeValueAsString(out) : blocksJson, removedEmpty, updatedBlocks);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("页面区块配置解析失败，安全下架已整体回滚");
        }
    }

    private List<ProductReferenceCheckResponse.ProductReferenceItem> collectProductReferences(
            List<SitePage> pages,
            SiteProduct product,
            boolean isLastPublishedProduct
    ) {
        List<ProductReferenceCheckResponse.ProductReferenceItem> refs = new ArrayList<>();
        for (SitePage page : pages) {
            scanPageBlocksForProduct(page, page.getPublishedBlocksJson(), "PUBLISHED", product, isLastPublishedProduct, refs);
            scanPageBlocksForProduct(page, page.getDraftBlocksJson(), "DRAFT", product, isLastPublishedProduct, refs);
        }
        return refs;
    }

    private void scanPageBlocksForProduct(
            SitePage page,
            String blocksJson,
            String scope,
            SiteProduct product,
            boolean isLastPublishedProduct,
            List<ProductReferenceCheckResponse.ProductReferenceItem> out
    ) {
        if (blocksJson == null || blocksJson.isBlank()) return;
        try {
            JsonNode root = objectMapper.readTree(blocksJson);
            if (!root.isArray()) return;
            String prodIdStr = String.valueOf(product.getId());
            String prodSlug = product.getSlug() == null ? "" : product.getSlug();

            for (JsonNode block : root) {
                if (!block.isObject()) continue;
                String blockId = block.path("id").asText("");
                String blockType = block.path("type").asText("");
                JsonNode props = block.path("props");
                boolean matched = false;
                boolean sole = false;

                if (props.isObject()) {
                    if (props.has("productIds") && props.get("productIds").isArray()) {
                        int total = props.get("productIds").size();
                        int matchCount = 0;
                        for (JsonNode n : props.get("productIds")) {
                            if (prodIdStr.equals(n.asText())) matchCount++;
                        }
                        if (matchCount > 0) {
                            matched = true;
                            sole = (total - matchCount) <= 0;
                        }
                    }
                    if (props.has("productSlugs") && props.get("productSlugs").isArray()) {
                        int total = props.get("productSlugs").size();
                        int matchCount = 0;
                        for (JsonNode n : props.get("productSlugs")) {
                            if (prodSlug.equals(n.asText())) matchCount++;
                        }
                        if (matchCount > 0) {
                            matched = true;
                            sole = sole || (total - matchCount) <= 0;
                        }
                    }
                    if ((props.has("featuredProductId") && prodIdStr.equals(props.get("featuredProductId").asText()))
                            || (props.has("productSlug") && prodSlug.equals(props.get("productSlug").asText()))) {
                        matched = true;
                        sole = true;
                    }
                }
                if (!matched && isLastPublishedProduct && ("product-grid".equals(blockType) || "product-catalog".equals(blockType))) {
                    matched = true;
                    sole = true;
                }

                if (matched) {
                    ProductReferenceCheckResponse.ProductReferenceItem item = new ProductReferenceCheckResponse.ProductReferenceItem();
                    item.setPageId(String.valueOf(page.getId()));
                    item.setPageTitle(page.getTitle());
                    item.setPagePath(page.getPath());
                    item.setBlockId(blockId);
                    item.setBlockType(blockType);
                    item.setScope(scope);
                    item.setSoleProduct(sole);
                    out.add(item);
                }
            }
        } catch (JsonProcessingException ignored) {
            // 扫描时忽略异常，实际下架在事务内严格校验
        }
    }

    private List<SitePublishCheckResponse.DependencyItem> scanUnpublishedDependencies(
            List<SitePage> pages,
            Map<String, SiteProduct> productById,
            Map<String, SiteProduct> productBySlug,
            Map<String, SiteArticle> articleById,
            Map<String, SiteArticle> articleBySlug,
            List<SiteSharedBlock> sharedBlocks,
            List<SiteContactForm> forms
    ) {
        List<SitePublishCheckResponse.DependencyItem> deps = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (SitePage page : pages) {
            if (page.getDraftBlocksJson() == null || page.getDraftBlocksJson().isBlank()) continue;
            try {
                JsonNode root = objectMapper.readTree(page.getDraftBlocksJson());
                if (!root.isArray()) continue;
                for (JsonNode block : root) {
                    String type = block.path("type").asText("");
                    JsonNode props = block.path("props");

                    // 检查显式引用的未发布产品
                    if (props.isObject()) {
                        checkProductRefList(props.get("productIds"), productById, page, deps, seen);
                        checkProductRefList(props.get("productSlugs"), productBySlug, page, deps, seen);
                        if (props.has("featuredProductId")) {
                            addDraftProductDep(productById.get(props.get("featuredProductId").asText()), page, deps, seen);
                        }
                        if (props.has("productSlug")) {
                            addDraftProductDep(productBySlug.get(props.get("productSlug").asText()), page, deps, seen);
                        }
                        checkArticleRefList(props.get("articleIds"), articleById, page, deps, seen);
                        checkArticleRefList(props.get("articleSlugs"), articleBySlug, page, deps, seen);
                    }

                    // 产品目录区块引用站点内未发布产品
                    if ("product-grid".equals(type) || "product-catalog".equals(type)) {
                        for (SiteProduct pr : productById.values()) {
                            addDraftProductDep(pr, page, deps, seen);
                        }
                    }
                    // 询盘表单区块引用未发布联系表单
                    if ("inquiry-form".equals(type)) {
                        for (SiteContactForm fm : forms) {
                            if (!STATUS_PUBLISHED.equals(fm.getPublishStatus()) && seen.add("FORM:" + fm.getId())) {
                                SitePublishCheckResponse.DependencyItem d = new SitePublishCheckResponse.DependencyItem();
                                d.setEntityType("FORM");
                                d.setEntityId(String.valueOf(fm.getId()));
                                d.setTitle(fm.getName());
                                d.setReferencedByPagePath(page.getPath());
                                d.setReason("页面包含联系表单区块，但表单尚未发布");
                                d.setBlocking(false);
                                deps.add(d);
                            }
                        }
                    }
                }
            } catch (JsonProcessingException ex) {
                SitePublishCheckResponse.DependencyItem d = new SitePublishCheckResponse.DependencyItem();
                d.setEntityType("PAGE");
                d.setEntityId(String.valueOf(page.getId()));
                d.setTitle(page.getTitle());
                d.setReferencedByPagePath(page.getPath());
                d.setReason("页面区块 JSON 格式异常");
                d.setBlocking(true);
                deps.add(d);
            }
        }

        // 未发布公共区块也是全站依赖
        for (SiteSharedBlock sb : sharedBlocks) {
            if (!STATUS_PUBLISHED.equals(sb.getPublishStatus()) && seen.add("SHARED:" + sb.getId())) {
                SitePublishCheckResponse.DependencyItem d = new SitePublishCheckResponse.DependencyItem();
                d.setEntityType("SHARED_BLOCK");
                d.setEntityId(String.valueOf(sb.getId()));
                d.setTitle(sb.getName());
                d.setReferencedByPagePath("/*");
                d.setReason("全站公共区块尚未发布");
                d.setBlocking(false);
                deps.add(d);
            }
        }
        return deps;
    }

    private void checkProductRefList(
            JsonNode arr,
            Map<String, SiteProduct> lookup,
            SitePage page,
            List<SitePublishCheckResponse.DependencyItem> deps,
            Set<String> seen
    ) {
        if (arr == null || !arr.isArray()) return;
        for (JsonNode n : arr) {
            addDraftProductDep(lookup.get(n.asText()), page, deps, seen);
        }
    }

    private void addDraftProductDep(
            SiteProduct pr,
            SitePage page,
            List<SitePublishCheckResponse.DependencyItem> deps,
            Set<String> seen
    ) {
        if (pr == null || STATUS_PUBLISHED.equals(pr.getPublishStatus())) return;
        if (seen.add("PRODUCT:" + pr.getId())) {
            SitePublishCheckResponse.DependencyItem d = new SitePublishCheckResponse.DependencyItem();
            d.setEntityType("PRODUCT");
            d.setEntityId(String.valueOf(pr.getId()));
            d.setTitle(pr.getName());
            d.setReferencedByPagePath(page.getPath());
            d.setReason("页面引用了尚未上架的草稿产品");
            d.setBlocking(false);
            deps.add(d);
        }
    }

    private void checkArticleRefList(
            JsonNode arr,
            Map<String, SiteArticle> lookup,
            SitePage page,
            List<SitePublishCheckResponse.DependencyItem> deps,
            Set<String> seen
    ) {
        if (arr == null || !arr.isArray()) return;
        for (JsonNode n : arr) {
            SiteArticle ar = lookup.get(n.asText());
            if (ar != null && !STATUS_PUBLISHED.equals(ar.getPublishStatus()) && seen.add("ARTICLE:" + ar.getId())) {
                SitePublishCheckResponse.DependencyItem d = new SitePublishCheckResponse.DependencyItem();
                d.setEntityType("ARTICLE");
                d.setEntityId(String.valueOf(ar.getId()));
                d.setTitle(ar.getTitle());
                d.setReferencedByPagePath(page.getPath());
                d.setReason("页面引用了尚未发布的草稿文章");
                d.setBlocking(false);
                deps.add(d);
            }
        }
    }

    private SiteReleaseSnapshot captureReleaseSnapshot(
            Site site,
            Long workspaceId,
            Long operatorId,
            String releaseNote,
            LocalDateTime now
    ) {
        List<SitePage> pubPages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getPublishStatus, STATUS_PUBLISHED)
        );
        List<Map<String, Object>> pageSnaps = new ArrayList<>();
        for (SitePage p : pubPages) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("pageId", p.getId());
            m.put("versionNo", p.getPublishedVersionNo() == null ? 1 : p.getPublishedVersionNo());
            m.put("title", p.getPublishedTitle() != null ? p.getPublishedTitle() : p.getTitle());
            m.put("path", p.getPath());
            m.put("blocksJson", p.getPublishedBlocksJson() != null ? p.getPublishedBlocksJson() : "[]");
            pageSnaps.add(m);
        }

        List<SiteProduct> pubProducts = productMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, site.getId())
                        .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
        );
        List<Map<String, Object>> prodSnaps = new ArrayList<>();
        for (SiteProduct pr : pubProducts) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("productId", pr.getId());
            m.put("versionNo", pr.getPublishedVersionNo() == null ? 1 : pr.getPublishedVersionNo());
            m.put("slug", pr.getSlug());
            m.put("snapshotJson", pr.getPublishedSnapshotJson() != null ? pr.getPublishedSnapshotJson() : "{}");
            prodSnaps.add(m);
        }

        List<SiteArticle> pubArticles = articleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, site.getId())
                        .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
        );
        List<Map<String, Object>> artSnaps = new ArrayList<>();
        for (SiteArticle ar : pubArticles) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("articleId", ar.getId());
            m.put("versionNo", ar.getPublishedVersionNo() == null ? 1 : ar.getPublishedVersionNo());
            m.put("slug", ar.getSlug());
            m.put("snapshotJson", ar.getPublishedSnapshotJson() != null ? ar.getPublishedSnapshotJson() : "{}");
            artSnaps.add(m);
        }

        List<SiteSharedBlock> pubShared = sharedBlockMapper.selectList(
                new LambdaQueryWrapper<SiteSharedBlock>()
                        .eq(SiteSharedBlock::getSiteId, site.getId())
                        .eq(SiteSharedBlock::getPublishStatus, STATUS_PUBLISHED)
        );
        List<Map<String, Object>> sharedSnaps = new ArrayList<>();
        for (SiteSharedBlock sb : pubShared) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slotKey", sb.getSlotKey());
            m.put("versionNo", sb.getPublishedVersionNo() == null ? 1 : sb.getPublishedVersionNo());
            m.put("configJson", sb.getPublishedConfigJson() != null ? sb.getPublishedConfigJson() : "{}");
            sharedSnaps.add(m);
        }

        int nextReleaseNo = findLatestReleaseNo(site.getId()) + 1;
        SiteReleaseSnapshot snap = new SiteReleaseSnapshot();
        snap.setWorkspaceId(workspaceId);
        snap.setSiteId(site.getId());
        snap.setReleaseNo(nextReleaseNo);
        snap.setReleaseNote(releaseNote);
        snap.setThemeConfigSnapshotJson(site.getThemeConfigJson() == null ? "{}" : site.getThemeConfigJson());
        snap.setBrandSnapshotJson(site.getBrandPublishedJson());
        snap.setPagesSnapshotJson(writeJsonQuiet(pageSnaps));
        snap.setProductsSnapshotJson(writeJsonQuiet(prodSnaps));
        snap.setArticlesSnapshotJson(writeJsonQuiet(artSnaps));
        snap.setSharedBlocksSnapshotJson(writeJsonQuiet(sharedSnaps));
        snap.setPublisherId(operatorId);
        snap.setCreateUserId(operatorId);
        snap.setUpdateUserId(operatorId);
        snap.setCreateTime(now);
        snap.setUpdateTime(now);
        snap.setIsDeleted(0);
        return snap;
    }

    private int findLatestReleaseNo(Long siteId) {
        SiteReleaseSnapshot latest = releaseSnapshotMapper.selectOne(
                new LambdaQueryWrapper<SiteReleaseSnapshot>()
                        .eq(SiteReleaseSnapshot::getSiteId, siteId)
                        .orderByDesc(SiteReleaseSnapshot::getReleaseNo)
                        .last("LIMIT 1")
        );
        return latest == null || latest.getReleaseNo() == null ? 0 : latest.getReleaseNo();
    }

    private long countOtherPublishedProducts(Long siteId, Long excludeProductId) {
        Long cnt = productMapper.selectCount(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
                        .ne(SiteProduct::getId, excludeProductId)
        );
        return cnt == null ? 0L : cnt;
    }

    private boolean isPagePending(SitePage p) {
        return !STATUS_PUBLISHED.equals(p.getPublishStatus())
                || !Objects.equals(p.getTitle(), p.getPublishedTitle())
                || !Objects.equals(p.getDraftBlocksJson(), p.getPublishedBlocksJson());
    }

    private boolean isProductPending(SiteProduct pr) {
        if (!STATUS_PUBLISHED.equals(pr.getPublishStatus()) || pr.getPublishedSnapshotJson() == null) {
            return true;
        }
        return pr.getLastPublishedTime() != null && pr.getUpdateTime() != null
                && pr.getUpdateTime().isAfter(pr.getLastPublishedTime());
    }

    private boolean isArticlePending(SiteArticle ar) {
        if (!STATUS_PUBLISHED.equals(ar.getPublishStatus()) || ar.getPublishedSnapshotJson() == null) {
            return true;
        }
        return ar.getLastPublishedTime() != null && ar.getUpdateTime() != null
                && ar.getUpdateTime().isAfter(ar.getLastPublishedTime());
    }

    private String rebuildProductSnapshotJson(SiteProductVersion ver) {
        try {
            ObjectNode obj = objectMapper.createObjectNode();
            obj.put("slug", ver.getSlugSnapshot());
            obj.put("name", ver.getNameSnapshot());
            obj.put("modelNo", ver.getModelNoSnapshot() == null ? "" : ver.getModelNoSnapshot());
            obj.put("description", ver.getDescriptionSnapshot() == null ? "" : ver.getDescriptionSnapshot());
            obj.put("categoryName", ver.getCategoryNameSnapshot() == null ? "" : ver.getCategoryNameSnapshot());
            obj.set("tags", parseArrayOrEmpty(ver.getTagsSnapshotJson()));
            obj.set("specs", parseArrayOrEmpty(ver.getSpecsSnapshotJson()));
            obj.set("images", parseArrayOrEmpty(ver.getImagesSnapshotJson()));
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("重建产品历史快照失败");
        }
    }

    private String rebuildArticleSnapshotJson(SiteArticleVersion ver, String fallbackBodyMediaJson) {
        try {
            ObjectNode obj = objectMapper.createObjectNode();
            obj.put("slug", ver.getSlugSnapshot());
            obj.put("title", ver.getTitleSnapshot());
            obj.put("summary", ver.getSummarySnapshot() == null ? "" : ver.getSummarySnapshot());
            obj.put("categoryName", ver.getCategoryNameSnapshot() == null ? "" : ver.getCategoryNameSnapshot());
            obj.set("tags", parseArrayOrEmpty(ver.getTagsSnapshotJson()));
            if (ver.getCoverImageAssetId() != null) {
                obj.put("coverImageAssetId", String.valueOf(ver.getCoverImageAssetId()));
            } else {
                obj.putNull("coverImageAssetId");
            }
            obj.put("bodyContent", ver.getBodySnapshot() == null ? "" : ver.getBodySnapshot());
            obj.set("bodyMediaAssetIds", parseArrayOrEmpty(fallbackBodyMediaJson));
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("重建文章历史快照失败");
        }
    }

    private String extractAssetIdListJson(String imagesSnapshotJson) {
        ArrayNode ids = objectMapper.createArrayNode();
        for (JsonNode n : parseArrayOrEmpty(imagesSnapshotJson)) {
            if (n.has("assetId")) {
                ids.add(n.get("assetId").asText());
            } else if (n.isTextual() || n.isNumber()) {
                ids.add(n.asText());
            }
        }
        return writeJsonQuiet(ids);
    }

    private void ensureProductSnapshotMediaPublic(String imagesSnapshotJson, Long operatorId) {
        for (JsonNode n : parseArrayOrEmpty(imagesSnapshotJson)) {
            String assetIdStr = n.has("assetId") ? n.get("assetId").asText() : n.asText();
            try {
                markAssetPublic(Long.parseLong(assetIdStr), operatorId);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void ensureProductSnapshotJsonImagesPublic(String snapshotJson, Long operatorId) {
        try {
            JsonNode root = objectMapper.readTree(snapshotJson);
            JsonNode imgs = root.path("images");
            if (imgs.isArray()) {
                for (JsonNode n : imgs) {
                    String assetIdStr = n.has("assetId") ? n.get("assetId").asText() : n.asText();
                    try {
                        markAssetPublic(Long.parseLong(assetIdStr), operatorId);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (JsonProcessingException ignored) {
        }
    }

    private void ensureArticleSnapshotJsonMediaPublic(String snapshotJson, Long operatorId) {
        try {
            JsonNode root = objectMapper.readTree(snapshotJson);
            if (root.has("coverImageAssetId") && !root.get("coverImageAssetId").isNull()) {
                try {
                    markAssetPublic(Long.parseLong(root.get("coverImageAssetId").asText()), operatorId);
                } catch (NumberFormatException ignored) {
                }
            }
            if (root.has("bodyMediaAssetIds") && root.get("bodyMediaAssetIds").isArray()) {
                for (JsonNode n : root.get("bodyMediaAssetIds")) {
                    try {
                        markAssetPublic(Long.parseLong(n.asText()), operatorId);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (JsonProcessingException ignored) {
        }
    }

    private void markAssetPublic(Long assetId, Long operatorId) {
        if (assetId == null) return;
        MediaAsset asset = mediaAssetMapper.selectById(assetId);
        if (asset != null && (asset.getIsPublic() == null || asset.getIsPublic() != 1)) {
            asset.setIsPublic(1);
            asset.setUpdateUserId(operatorId);
            asset.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            mediaAssetMapper.updateById(asset);
        }
    }

    private JsonNode parseArrayOrEmpty(String raw) {
        if (raw == null || raw.isBlank()) return objectMapper.createArrayNode();
        try {
            JsonNode n = objectMapper.readTree(raw);
            return n.isArray() ? n : objectMapper.createArrayNode();
        } catch (JsonProcessingException ex) {
            return objectMapper.createArrayNode();
        }
    }

    private Map<Long, JsonNode> indexByLongId(String arrJson, String key) {
        Map<Long, JsonNode> map = new HashMap<>();
        for (JsonNode n : parseArrayOrEmpty(arrJson)) {
            if (n.has(key)) {
                map.put(n.get(key).asLong(), n);
            }
        }
        return map;
    }

    private Map<String, JsonNode> indexByStringKey(String arrJson, String key) {
        Map<String, JsonNode> map = new HashMap<>();
        for (JsonNode n : parseArrayOrEmpty(arrJson)) {
            if (n.has(key)) {
                map.put(n.get(key).asText(), n);
            }
        }
        return map;
    }

    private String writeJsonQuiet(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private SitePublishCheckResponse.PendingItem toPending(
            String type, String id, String title, String pathOrSlug, String status, LocalDateTime updateTime
    ) {
        SitePublishCheckResponse.PendingItem item = new SitePublishCheckResponse.PendingItem();
        item.setEntityType(type);
        item.setEntityId(id);
        item.setTitle(title);
        item.setPathOrSlug(pathOrSlug);
        item.setPublishStatus(status);
        item.setUpdateTime(updateTime);
        return item;
    }

    private SiteReleaseResponse toReleaseResponse(SiteReleaseSnapshot snap) {
        SiteReleaseResponse resp = new SiteReleaseResponse();
        resp.setId(String.valueOf(snap.getId()));
        resp.setSiteId(String.valueOf(snap.getSiteId()));
        resp.setReleaseNo(snap.getReleaseNo());
        resp.setReleaseNote(snap.getReleaseNote());
        resp.setPublishedPageCount(parseArrayOrEmpty(snap.getPagesSnapshotJson()).size());
        resp.setPublishedProductCount(parseArrayOrEmpty(snap.getProductsSnapshotJson()).size());
        resp.setPublishedArticleCount(parseArrayOrEmpty(snap.getArticlesSnapshotJson()).size());
        resp.setCreateTime(snap.getCreateTime());
        return resp;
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
        if (site == null) throw BusinessException.notFound("站点不存在或无权访问");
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
        if (page == null) throw BusinessException.notFound("页面不存在或无权访问");
        return page;
    }

    private SiteProduct findOwnedProduct(Long productId, Long siteId, Long workspaceId) {
        SiteProduct product = productMapper.selectOne(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getId, productId)
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (product == null) throw BusinessException.notFound("产品不存在或无权访问");
        return product;
    }

    private SiteArticle findOwnedArticle(Long articleId, Long siteId, Long workspaceId) {
        SiteArticle article = articleMapper.selectOne(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getId, articleId)
                        .eq(SiteArticle::getSiteId, siteId)
                        .eq(SiteArticle::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (article == null) throw BusinessException.notFound("文章不存在或无权访问");
        return article;
    }
}
