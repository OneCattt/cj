package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.ProductCategoryResponse;
import com.cj.cms.dto.ProductSpecItem;
import com.cj.cms.dto.PublicProductDetailResponse;
import com.cj.cms.dto.PublicProductListResponse;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.dto.PublishProductResponse;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.SiteProductCategory;
import com.cj.cms.entity.SiteProductVersion;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SiteProductCategoryMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.mapper.SiteProductVersionMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 站点产品单独发布、公开产品列表/详情解析及已发布图片受控读取服务（Q6、Q11、Q48、Q49、Q58）。
 * 单独发布单个产品绝不触碰其他草稿产品或页面草稿；发布失败整体回滚并保留上一版线上快照。
 */
@Service
public class ProductPublishService {

    private static final Logger log = LoggerFactory.getLogger(ProductPublishService.class);
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SiteMapper siteMapper;
    private final SiteCustomDomainMapper siteCustomDomainMapper;
    private final SitePageMapper sitePageMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteProductCategoryMapper categoryMapper;
    private final SiteProductVersionMapper siteProductVersionMapper;
    private final SiteArticleMapper siteArticleMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final WorkspaceMediaService workspaceMediaService;
    private final PublicMediaRefIndexService publicMediaRefIndexService;
    private final SystemAuditLogService auditLogService;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public ProductPublishService(
            SiteMapper siteMapper,
            SiteCustomDomainMapper siteCustomDomainMapper,
            SitePageMapper sitePageMapper,
            SiteProductMapper siteProductMapper,
            SiteProductCategoryMapper categoryMapper,
            SiteProductVersionMapper siteProductVersionMapper,
            SiteArticleMapper siteArticleMapper,
            MediaAssetMapper mediaAssetMapper,
            WorkspaceMediaService workspaceMediaService,
            PublicMediaRefIndexService publicMediaRefIndexService,
            SystemAuditLogService auditLogService,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteCustomDomainMapper = siteCustomDomainMapper;
        this.sitePageMapper = sitePageMapper;
        this.siteProductMapper = siteProductMapper;
        this.categoryMapper = categoryMapper;
        this.siteProductVersionMapper = siteProductVersionMapper;
        this.siteArticleMapper = siteArticleMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.workspaceMediaService = workspaceMediaService;
        this.publicMediaRefIndexService = publicMediaRefIndexService;
        this.auditLogService = auditLogService;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 单独发布指定产品：校验草稿与图片有效性，原子写入不可变版本快照并更新当前线上版本（Q11）。
     * 任意校验或写入异常均整体回滚，确保线上仍可正常访问上一版。
     */
    public PublishProductResponse publishProduct(Long siteId, Long productId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProduct product = siteProductMapper.selectOwnedForUpdate(productId, site.getId(), workspaceId);
            if (product == null) {
                throw BusinessException.notFound("产品不存在或无权访问");
            }

            String name = product.getName() == null ? "" : product.getName().trim();
            if (name.isEmpty()) {
                throw BusinessException.badRequest("产品名称不能为空，无法发布");
            }
            String modelNo = product.getModelNo() == null ? "" : product.getModelNo().trim();
            String description = product.getDescription() == null ? "" : product.getDescription();
            String categoryName = product.getCategoryName() == null ? "" : product.getCategoryName().trim();
            List<String> tags = readTagsJson(product.getTagsJson());
            List<ProductSpecItem> specs = readSpecsJson(product.getSpecsJson());

            List<SnapshotImage> verifiedImages = verifyDraftImagesForPublish(product.getImagesJson(), workspaceId);
            String verifiedImagesJson = writeJson(verifiedImages);
            String tagsJson = writeJson(tags);
            String specsJson = writeJson(specs);

            PublishedProductSnapshot snapshot = new PublishedProductSnapshot(
                    product.getSlug(),
                    name,
                    modelNo,
                    description,
                    categoryName,
                    tags,
                    specs,
                    verifiedImages
            );
            String snapshotJson = writeJson(snapshot);

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVersion = (product.getPublishedVersionNo() == null ? 0 : product.getPublishedVersionNo()) + 1;

            SiteProductVersion versionRecord = new SiteProductVersion();
            versionRecord.setWorkspaceId(workspaceId);
            versionRecord.setSiteId(site.getId());
            versionRecord.setProductId(product.getId());
            versionRecord.setVersionNo(nextVersion);
            versionRecord.setSlugSnapshot(product.getSlug());
            versionRecord.setNameSnapshot(name);
            versionRecord.setModelNoSnapshot(modelNo);
            versionRecord.setDescriptionSnapshot(description);
            versionRecord.setCategoryNameSnapshot(categoryName);
            versionRecord.setTagsSnapshotJson(tagsJson);
            versionRecord.setSpecsSnapshotJson(specsJson);
            versionRecord.setImagesSnapshotJson(verifiedImagesJson);
            versionRecord.setPublisherId(principal.userId());
            versionRecord.setCreateUserId(principal.userId());
            versionRecord.setUpdateUserId(principal.userId());
            versionRecord.setCreateTime(now);
            versionRecord.setUpdateTime(now);
            versionRecord.setIsDeleted(0);
            siteProductVersionMapper.insert(versionRecord);

            product.setPublishStatus(STATUS_PUBLISHED);
            product.setPublishedVersionNo(nextVersion);
            product.setPublishedSnapshotJson(snapshotJson);
            product.setLastPublishedTime(now);
            product.setUpdateUserId(principal.userId());
            product.setUpdateTime(now);
            siteProductMapper.updateById(product);

            markAssetsPublic(verifiedImages, principal.userId(), now);
            publicMediaRefIndexService.syncProductFromEntity(product, principal.userId());

            if (!STATUS_PUBLISHED.equals(site.getPublishStatus())) {
                site.setPublishStatus(STATUS_PUBLISHED);
                site.setUpdateUserId(principal.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);
            }

            log.info("产品单独发布成功: workspaceId={}, siteId={}, productId={}, slug={}, versionNo={}, images={}",
                    workspaceId, site.getId(), product.getId(), product.getSlug(), nextVersion, verifiedImages.size());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PRODUCT_PUBLISH",
                    site.getId(),
                    "SITE_PRODUCT",
                    String.valueOf(product.getId()),
                    Map.of("slug", product.getSlug(), "versionNo", nextVersion)
            );

            PublishProductResponse resp = new PublishProductResponse();
            resp.setProductId(String.valueOf(product.getId()));
            resp.setSiteId(String.valueOf(site.getId()));
            resp.setSlug(product.getSlug());
            resp.setTestDomain(site.getTestDomain());
            resp.setPublicPath("/products/" + product.getSlug());
            resp.setPublishedVersionNo(nextVersion);
            resp.setPublishedTime(now);
            return resp;
        });
    }

    /**
     * 按域名解析公开产品列表（默认第 1 页），严格从已发布快照读取。
     */
    public PublicProductListResponse resolvePublicProducts(String rawHost) {
        return resolvePublicProducts(rawHost, null, null, null, 1, 100);
    }

    /**
     * 按域名、分类、标签、关键词与分页参数解析公开产品列表（Issue #14 · Q11、Q49）。
     * 跨页筛选严格覆盖全部已发布快照，且包含已维护的空分类以展示可识别空状态。
     */
    public PublicProductListResponse resolvePublicProducts(
            String rawHost,
            String category,
            String tag,
            String keyword,
            int page,
            int pageSize
    ) {
        String host = normalizeHost(rawHost);
        Site site = findActiveSiteByHost(host);

        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String catFilter = category == null ? "" : category.trim();
        String tagFilter = tag == null ? "" : tag.trim();
        String kwFilter = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<SiteProduct> publishedEntities = queryPublishedProducts(site.getId());
        List<PublicProductListResponse.ProductItem> allPublished = publishedEntities.stream()
                .map(this::toPublicListItem)
                .filter(item -> item != null)
                .toList();

        List<SiteProductCategory> managedCategories = categoryMapper.selectList(
                new LambdaQueryWrapper<SiteProductCategory>()
                        .eq(SiteProductCategory::getSiteId, site.getId())
                        .orderByAsc(SiteProductCategory::getSortOrder)
                        .orderByAsc(SiteProductCategory::getId)
        );

        boolean productsPagePublished = isProductsPagePublished(site.getId());
        if (allPublished.isEmpty() && managedCategories.isEmpty() && !productsPagePublished) {
            throw BusinessException.notFound("当前站点尚未发布任何产品");
        }

        // 统计各分类已发布产品数量，并合并已维护分类（包含 0 个产品的空分类）与已发布产品中的分类
        Map<String, Long> publishedCountByLowerCat = allPublished.stream()
                .filter(item -> item.getCategoryName() != null && !item.getCategoryName().isBlank())
                .collect(Collectors.groupingBy(
                        item -> item.getCategoryName().trim().toLowerCase(Locale.ROOT),
                        Collectors.counting()
                ));

        Map<String, ProductCategoryResponse> categoryMap = new LinkedHashMap<>();
        for (SiteProductCategory mc : managedCategories) {
            String lower = mc.getName().trim().toLowerCase(Locale.ROOT);
            ProductCategoryResponse dto = new ProductCategoryResponse();
            dto.setId(String.valueOf(mc.getId()));
            dto.setName(mc.getName());
            dto.setSlug(mc.getSlug());
            dto.setSortOrder(mc.getSortOrder() == null ? 0 : mc.getSortOrder());
            dto.setProductCount(publishedCountByLowerCat.getOrDefault(lower, 0L));
            categoryMap.putIfAbsent(lower, dto);
        }
        for (PublicProductListResponse.ProductItem item : allPublished) {
            if (item.getCategoryName() == null || item.getCategoryName().isBlank()) continue;
            String trimmed = item.getCategoryName().trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            categoryMap.computeIfAbsent(lower, k -> {
                ProductCategoryResponse dto = new ProductCategoryResponse();
                dto.setName(trimmed);
                dto.setSlug(WorkspaceProductService.slugify(trimmed));
                dto.setSortOrder(999);
                dto.setProductCount(publishedCountByLowerCat.getOrDefault(lower, 0L));
                return dto;
            });
        }

        LinkedHashSet<String> availableTags = new LinkedHashSet<>();
        for (PublicProductListResponse.ProductItem item : allPublished) {
            if (item.getTags() != null) {
                availableTags.addAll(item.getTags());
            }
        }

        String catFilterLower = catFilter.toLowerCase(Locale.ROOT);
        String tagFilterLower = tagFilter.toLowerCase(Locale.ROOT);
        List<PublicProductListResponse.ProductItem> filtered = allPublished.stream().filter(item -> {
            if (!catFilterLower.isEmpty()) {
                String cName = item.getCategoryName() == null ? "" : item.getCategoryName().trim().toLowerCase(Locale.ROOT);
                String cSlug = WorkspaceProductService.slugify(cName);
                if (!cName.equals(catFilterLower) && !cSlug.equals(catFilterLower)) {
                    return false;
                }
            }
            if (!tagFilterLower.isEmpty()) {
                boolean hasTag = item.getTags() != null && item.getTags().stream()
                        .anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(tagFilterLower));
                if (!hasTag) {
                    return false;
                }
            }
            if (!kwFilter.isEmpty()) {
                String text = ((item.getName() == null ? "" : item.getName()) + " "
                        + (item.getModelNo() == null ? "" : item.getModelNo()) + " "
                        + (item.getSummary() == null ? "" : item.getSummary())).toLowerCase(Locale.ROOT);
                if (!text.contains(kwFilter)) {
                    return false;
                }
            }
            return true;
        }).toList();

        int fromIndex = Math.min((safePage - 1) * safeSize, filtered.size());
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());
        List<PublicProductListResponse.ProductItem> pageItems = filtered.subList(fromIndex, toIndex);

        PublicProductListResponse resp = new PublicProductListResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setHost(host);
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setThemeConfigJson(site.getThemeConfigJson());
        resp.setSiteBrandJson(site.getBrandPublishedJson());
        resp.setNavPages(buildPublicNavPages(site.getId(), !allPublished.isEmpty()));
        resp.setPage(safePage);
        resp.setPageSize(safeSize);
        resp.setTotal(filtered.size());
        resp.setActiveCategory(catFilter);
        resp.setActiveTag(tagFilter);
        resp.setCategories(new ArrayList<>(categoryMap.values()));
        resp.setAvailableTags(new ArrayList<>(availableTags));
        resp.setProducts(pageItems);
        return resp;
    }

    /**
     * 按域名与产品 slug 解析单个已发布产品详情，严格从已发布快照读取，草稿产品返回 404（Q11、Q49）。
     */
    public PublicProductDetailResponse resolvePublicProductDetail(String rawHost, String rawSlug) {
        String host = normalizeHost(rawHost);
        String slug = rawSlug == null ? "" : rawSlug.trim();
        if (slug.isEmpty()) {
            throw BusinessException.notFound("产品不存在或尚未发布");
        }
        Site site = findActiveSiteByHost(host);

        SiteProduct product = siteProductMapper.selectOne(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, site.getId())
                        .eq(SiteProduct::getSlug, slug)
                        .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
                        .last("LIMIT 1")
        );
        if (product == null || product.getPublishedSnapshotJson() == null) {
            throw BusinessException.notFound("产品不存在或尚未发布");
        }

        PublishedProductSnapshot snapshot = readSnapshot(product.getPublishedSnapshotJson());
        if (snapshot == null) {
            throw BusinessException.notFound("产品发布快照无效");
        }

        List<PublicProductDetailResponse.PublicProductImage> images = snapshot.images() == null
                ? List.of()
                : snapshot.images().stream()
                .map(img -> new PublicProductDetailResponse.PublicProductImage(
                        img.assetId(),
                        img.originalName(),
                        buildPublicMediaUrl(img.assetId())
                ))
                .toList();

        PublicProductDetailResponse resp = new PublicProductDetailResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setSiteName(site.getName());
        resp.setHost(host);
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setThemeConfigJson(site.getThemeConfigJson());
        resp.setSiteBrandJson(site.getBrandPublishedJson());
        resp.setNavPages(buildPublicNavPages(site.getId(), true));
        resp.setProductId(String.valueOf(product.getId()));
        resp.setSlug(snapshot.slug());
        resp.setName(snapshot.name());
        resp.setModelNo(snapshot.modelNo() == null ? "" : snapshot.modelNo());
        resp.setDescription(snapshot.description() == null ? "" : snapshot.description());
        resp.setCategoryName(snapshot.categoryName() == null ? "" : snapshot.categoryName());
        resp.setTags(snapshot.tags() == null ? List.of() : snapshot.tags());
        resp.setSpecs(snapshot.specs() == null ? List.of() : snapshot.specs());
        resp.setImages(images);
        resp.setPublishedVersionNo(product.getPublishedVersionNo() == null ? 1 : product.getPublishedVersionNo());
        resp.setLastPublishedTime(product.getLastPublishedTime());
        return resp;
    }

    /**
     * 按域名受控读取公开图片：仅放行属于该活跃站点已发布产品快照引用的图片，
     * 绝不暴露未发布草稿产品（如产品 A）或未发布草稿版本的新增图片（Q11、Q48、Q49）。
     */
    public WorkspaceMediaService.LoadedMedia loadPublicProductMedia(String rawHost, Long assetId) {
        String host = normalizeHost(rawHost);
        Site site = findActiveSiteByHost(host);

        MediaAsset asset = mediaAssetMapper.selectOne(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getId, assetId)
                        .eq(MediaAsset::getWorkspaceId, site.getWorkspaceId())
                        .last("LIMIT 1")
        );
        if (asset == null) {
            throw BusinessException.notFound("图片不存在或未公开");
        }

        if (publicMediaRefIndexService.isUseRefIndex()) {
            // Issue #75：按 (site_id, asset_id, is_deleted) O(1) 联合索引精确判断，彻底消除全站产品/文章快照扫描
            if (!publicMediaRefIndexService.isAssetPublishedOnSite(site.getId(), assetId)) {
                throw BusinessException.notFound("图片尚未随产品或文章发布");
            }
        } else {
            String targetAssetId = String.valueOf(assetId);
            boolean referencedByPublishedProduct = queryPublishedProducts(site.getId()).stream()
                    .map(p -> readSnapshot(p.getPublishedSnapshotJson()))
                    .filter(s -> s != null && s.images() != null)
                    .anyMatch(s -> s.images().stream().anyMatch(img -> targetAssetId.equals(img.assetId())));

            boolean referencedByPublishedArticle = !referencedByPublishedProduct && siteArticleMapper.selectList(
                    new LambdaQueryWrapper<SiteArticle>()
                            .eq(SiteArticle::getSiteId, site.getId())
                            .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
                            .isNotNull(SiteArticle::getPublishedSnapshotJson)
            ).stream().anyMatch(a -> publicMediaRefIndexService.extractArticleSnapshotAssetIds(a.getPublishedSnapshotJson()).contains(assetId));

            if (!referencedByPublishedProduct && !referencedByPublishedArticle) {
                throw BusinessException.notFound("图片尚未随产品或文章发布");
            }
        }

        // 前台优先加载派生压缩图，保留原图用于后台管理与裁剪（Issue #20 · Q54）
        return workspaceMediaService.loadPublicMediaVariant(asset, true);
    }

    /**
     * 查询指定站点已发布产品摘要（供公开页面渲染服务组装首页推荐产品与导航链接）。
     */
    public List<PublicProductListResponse.ProductItem> listPublishedProductItems(Long siteId) {
        return queryPublishedProducts(siteId).stream()
                .map(this::toPublicListItem)
                .filter(item -> item != null)
                .toList();
    }

    /**
     * 组装站点公开导航：包含全部已发布页面；若存在已发布产品且导航中尚无 /products 则自动补充。
     */
    public List<PublicSitePageResponse.NavItem> buildPublicNavPages(Long siteId, boolean hasPublishedProducts) {
        List<SitePage> publishedPages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getPublishStatus, STATUS_PUBLISHED)
                        .orderByAsc(SitePage::getSortOrder)
                        .orderByAsc(SitePage::getId)
        );
        Map<String, PublicSitePageResponse.NavItem> navMap = new LinkedHashMap<>();
        for (SitePage item : publishedPages) {
            String title = item.getPublishedTitle() != null ? item.getPublishedTitle() : item.getTitle();
            navMap.putIfAbsent(item.getPath(), new PublicSitePageResponse.NavItem(title, item.getPath()));
        }
        if (hasPublishedProducts && !navMap.containsKey("/products")) {
            navMap.put("/products", new PublicSitePageResponse.NavItem("Products", "/products"));
        }
        Long publishedArticleCount = siteArticleMapper.selectCount(
                new LambdaQueryWrapper<SiteArticle>()
                        .eq(SiteArticle::getSiteId, siteId)
                        .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
        );
        if (publishedArticleCount != null && publishedArticleCount > 0 && !navMap.containsKey("/articles")) {
            navMap.put("/articles", new PublicSitePageResponse.NavItem("Articles", "/articles"));
        }
        return new ArrayList<>(navMap.values());
    }

    public static String buildPublicMediaUrl(String assetId) {
        return "/api/public/media/" + assetId;
    }

    private List<SiteProduct> queryPublishedProducts(Long siteId) {
        return siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
                        .isNotNull(SiteProduct::getPublishedSnapshotJson)
                        .orderByDesc(SiteProduct::getLastPublishedTime)
                        .orderByDesc(SiteProduct::getId)
        );
    }

    private boolean isProductsPagePublished(Long siteId) {
        Long count = sitePageMapper.selectCount(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getPath, "/products")
                        .eq(SitePage::getPublishStatus, STATUS_PUBLISHED)
        );
        return count != null && count > 0;
    }

    private List<SnapshotImage> verifyDraftImagesForPublish(String draftImagesJson, Long workspaceId) {
        if (draftImagesJson == null || draftImagesJson.isBlank()) {
            return List.of();
        }
        List<SnapshotImage> rawImages;
        try {
            rawImages = objectMapper.readValue(draftImagesJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("产品草稿图片数据损坏，无法发布");
        }
        if (rawImages.isEmpty()) {
            return List.of();
        }
        List<Long> assetIds = new ArrayList<>(rawImages.size());
        for (SnapshotImage img : rawImages) {
            try {
                assetIds.add(Long.parseLong(img.assetId()));
            } catch (NumberFormatException ex) {
                throw BusinessException.badRequest("产品引用了非法的图片素材，无法发布");
            }
        }
        List<MediaAsset> existingAssets = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .in(MediaAsset::getId, assetIds)
        );
        Map<Long, MediaAsset> byId = existingAssets.stream()
                .collect(Collectors.toMap(MediaAsset::getId, Function.identity()));

        List<SnapshotImage> verified = new ArrayList<>(assetIds.size());
        for (Long id : assetIds) {
            MediaAsset asset = byId.get(id);
            if (asset == null) {
                throw BusinessException.badRequest("产品草稿引用的部分图片已失效或不存在，发布已中止，线上旧版未受影响");
            }
            Path filePath = resolveSafePath(asset.getStorageKey());
            if (!Files.exists(filePath)) {
                throw BusinessException.badRequest("产品草稿引用的图片文件缺失，发布已中止，线上旧版未受影响");
            }
            verified.add(new SnapshotImage(
                    String.valueOf(asset.getId()),
                    asset.getOriginalName(),
                    asset.getContentType(),
                    asset.getFileSizeBytes() == null ? 0L : asset.getFileSizeBytes()
            ));
        }
        return verified;
    }

    private void markAssetsPublic(List<SnapshotImage> images, Long operatorId, LocalDateTime now) {
        for (SnapshotImage img : images) {
            MediaAsset update = new MediaAsset();
            update.setId(Long.parseLong(img.assetId()));
            update.setIsPublic(1);
            update.setUpdateUserId(operatorId);
            update.setUpdateTime(now);
            mediaAssetMapper.updateById(update);
        }
    }

    private PublicProductListResponse.ProductItem toPublicListItem(SiteProduct product) {
        PublishedProductSnapshot snapshot = readSnapshot(product.getPublishedSnapshotJson());
        if (snapshot == null) {
            return null;
        }
        PublicProductListResponse.ProductItem item = new PublicProductListResponse.ProductItem();
        item.setId(String.valueOf(product.getId()));
        item.setSlug(snapshot.slug());
        item.setName(snapshot.name());
        item.setModelNo(snapshot.modelNo() == null ? "" : snapshot.modelNo());
        item.setCategoryName(snapshot.categoryName() == null ? "" : snapshot.categoryName());
        item.setTags(snapshot.tags() == null ? List.of() : snapshot.tags());
        item.setSummary(buildSummary(snapshot.description()));
        List<SnapshotImage> imgs = snapshot.images() == null ? List.of() : snapshot.images();
        item.setImageCount(imgs.size());
        if (!imgs.isEmpty()) {
            item.setCoverImageUrl(buildPublicMediaUrl(imgs.get(0).assetId()));
        }
        item.setPublishedVersionNo(product.getPublishedVersionNo() == null ? 1 : product.getPublishedVersionNo());
        item.setLastPublishedTime(product.getLastPublishedTime());
        return item;
    }

    private String buildSummary(String description) {
        if (description == null || description.isBlank()) {
            return "";
        }
        String compact = description.replaceAll("\\s+", " ").trim();
        return compact.length() > 140 ? compact.substring(0, 140) + "..." : compact;
    }

    private Site findActiveSiteByHost(String host) {
        if (host.isEmpty()) {
            throw BusinessException.notFound("未指定有效的访问域名");
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null) {
            SiteCustomDomain custom = siteCustomDomainMapper.selectOne(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getDomainName, host)
                            .eq(SiteCustomDomain::getOwnershipVerified, 1)
                            .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                            .last("LIMIT 1")
            );
            if (custom != null) {
                site = siteMapper.selectById(custom.getSiteId());
            }
        }
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }
        return site;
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

    private Path resolveSafePath(String storageKey) {
        Path root = Paths.get(cjProperties.getStorage().getLocalDir()).toAbsolutePath().normalize();
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw BusinessException.badRequest("非法的存储路径");
        }
        return resolved;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化发布快照失败", ex);
        }
    }

    private PublishedProductSnapshot readSnapshot(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawJson, PublishedProductSnapshot.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private List<String> readTagsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private List<ProductSpecItem> readSpecsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private record SnapshotImage(
            String assetId,
            String originalName,
            String contentType,
            long fileSizeBytes
    ) {
    }

    private record PublishedProductSnapshot(
            String slug,
            String name,
            String modelNo,
            String description,
            String categoryName,
            List<String> tags,
            List<ProductSpecItem> specs,
            List<SnapshotImage> images
    ) {
    }
}
