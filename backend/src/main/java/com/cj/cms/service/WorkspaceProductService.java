package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.CreateProductCategoryRequest;
import com.cj.cms.dto.ProductCategoryResponse;
import com.cj.cms.dto.ProductDetailResponse;
import com.cj.cms.dto.ProductSpecItem;
import com.cj.cms.dto.ProductSummaryResponse;
import com.cj.cms.dto.SaveProductDraftRequest;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.SiteProductCategory;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductCategoryMapper;
import com.cj.cms.mapper.SiteProductMapper;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 客户工作台：站点产品草稿录入、重开编辑与私有预览服务（Q6、Q48）。
 * 所有读写严格校验工作空间与站点归属，且保存草稿绝不对外公开。
 */
@Service
public class WorkspaceProductService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceProductService.class);
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SiteMapper siteMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteProductCategoryMapper categoryMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceProductService(
            SiteMapper siteMapper,
            SiteProductMapper siteProductMapper,
            SiteProductCategoryMapper categoryMapper,
            MediaAssetMapper mediaAssetMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteProductMapper = siteProductMapper;
        this.categoryMapper = categoryMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询指定站点下的产品草稿列表（仅当前工作空间可见）。
     */
    public List<ProductSummaryResponse> listProducts(Long siteId, AuthPrincipal principal) {
        return listProducts(siteId, null, null, null, null, principal);
    }

    /**
     * 按分类、标签、发布状态与关键词筛选指定站点下的产品草稿列表（与 Excel 导出共用筛选逻辑，Issues #14、#15）。
     */
    public List<ProductSummaryResponse> listProducts(
            Long siteId,
            String category,
            String tag,
            String publishStatus,
            String keyword,
            AuthPrincipal principal
    ) {
        return queryFilteredProductEntities(siteId, category, tag, publishStatus, keyword, principal)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    /**
     * 查询符合筛选条件的全部站点产品实体（跨全量记录不分页，供列表与 Excel 导出一致复用）。
     */
    public List<SiteProduct> queryFilteredProductEntities(
            Long siteId,
            String category,
            String tag,
            String publishStatus,
            String keyword,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteProduct> products = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
                        .eq(SiteProduct::getSiteId, site.getId())
                        .orderByDesc(SiteProduct::getUpdateTime)
                        .orderByDesc(SiteProduct::getId)
        );
        String catFilter = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String tagFilter = tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
        String statusFilter = publishStatus == null ? "" : publishStatus.trim().toUpperCase(Locale.ROOT);
        String kwFilter = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        return products.stream().filter(p -> {
            if (!catFilter.isEmpty()) {
                String pCat = p.getCategoryName() == null ? "" : p.getCategoryName().trim().toLowerCase(Locale.ROOT);
                String pSlug = slugify(pCat);
                if (!pCat.equals(catFilter) && !pSlug.equals(catFilter)) {
                    return false;
                }
            }
            if (!tagFilter.isEmpty()) {
                List<String> pTags = readTagsJson(p.getTagsJson());
                boolean matched = pTags.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(tagFilter));
                if (!matched) {
                    return false;
                }
            }
            if (!statusFilter.isEmpty() && !statusFilter.equalsIgnoreCase(p.getPublishStatus())) {
                return false;
            }
            if (!kwFilter.isEmpty()) {
                String haystack = ((p.getName() == null ? "" : p.getName()) + " "
                        + (p.getModelNo() == null ? "" : p.getModelNo()) + " "
                        + (p.getSlug() == null ? "" : p.getSlug()) + " "
                        + (p.getCategoryName() == null ? "" : p.getCategoryName())).toLowerCase(Locale.ROOT);
                if (!haystack.contains(kwFilter)) {
                    return false;
                }
            }
            return true;
        }).toList();
    }

    /**
     * 查询站点下已维护的产品分类（包含 0 个产品的空分类）及各分类下产品数（Issue #14）。
     */
    public List<ProductCategoryResponse> listCategories(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteProductCategory> categories = categoryMapper.selectList(
                new LambdaQueryWrapper<SiteProductCategory>()
                        .eq(SiteProductCategory::getWorkspaceId, workspaceId)
                        .eq(SiteProductCategory::getSiteId, site.getId())
                        .orderByAsc(SiteProductCategory::getSortOrder)
                        .orderByAsc(SiteProductCategory::getId)
        );
        List<SiteProduct> products = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
                        .eq(SiteProduct::getSiteId, site.getId())
        );
        Map<String, Long> countByLowerName = products.stream()
                .filter(p -> p.getCategoryName() != null && !p.getCategoryName().isBlank())
                .collect(Collectors.groupingBy(
                        p -> p.getCategoryName().trim().toLowerCase(Locale.ROOT),
                        Collectors.counting()
                ));

        return categories.stream().map(cat -> {
            ProductCategoryResponse resp = new ProductCategoryResponse();
            resp.setId(String.valueOf(cat.getId()));
            resp.setName(cat.getName());
            resp.setSlug(cat.getSlug());
            resp.setSortOrder(cat.getSortOrder() == null ? 0 : cat.getSortOrder());
            resp.setProductCount(countByLowerName.getOrDefault(cat.getName().trim().toLowerCase(Locale.ROOT), 0L));
            return resp;
        }).toList();
    }

    /**
     * 新增站点产品分类（同站点内按 slug 幂等去重，支持创建空分类，Issue #14）。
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
            SiteProductCategory cat = ensureCategoryExists(workspaceId, site.getId(), name, sortOrder, principal.userId());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PRODUCT_CATEGORY_CREATE",
                    site.getId(),
                    "SITE_PRODUCT_CATEGORY",
                    String.valueOf(cat.getId()),
                    Map.of("name", cat.getName(), "slug", cat.getSlug())
            );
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
     * 逻辑删除站点产品分类（保留历史产品字段，不物理删除）。
     */
    public void deleteCategory(Long siteId, Long categoryId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProductCategory cat = categoryMapper.selectOne(
                    new LambdaQueryWrapper<SiteProductCategory>()
                            .eq(SiteProductCategory::getId, categoryId)
                            .eq(SiteProductCategory::getSiteId, site.getId())
                            .eq(SiteProductCategory::getWorkspaceId, workspaceId)
                            .last("LIMIT 1")
            );
            if (cat == null) {
                throw BusinessException.notFound("分类不存在或无权访问");
            }
            cat.setUpdateUserId(principal.userId());
            cat.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            categoryMapper.updateById(cat);
            categoryMapper.deleteById(cat.getId());
        });
    }

    /**
     * 确保指定分类在站点分类表中存在（同站点同 slug 幂等复用）。
     */
    public SiteProductCategory ensureCategoryExists(
            Long workspaceId,
            Long siteId,
            String rawName,
            int sortOrder,
            Long operatorId
    ) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            return null;
        }
        String slug = slugify(name);
        SiteProductCategory existing = categoryMapper.selectOne(
                new LambdaQueryWrapper<SiteProductCategory>()
                        .eq(SiteProductCategory::getSiteId, siteId)
                        .eq(SiteProductCategory::getSlug, slug)
                        .last("LIMIT 1")
        );
        if (existing != null) {
            return existing;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SiteProductCategory cat = new SiteProductCategory();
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

    /**
     * 获取指定产品的草稿详情与私有预览数据，匿名或跨工作空间/跨站点不可访问（Q6、Q48）。
     */
    public ProductDetailResponse getProductDetail(Long siteId, Long productId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SiteProduct product = findOwnedProduct(productId, site.getId(), workspaceId);
        return toDetail(site, product, false);
    }

    /**
     * 新建产品草稿，支持 {@code requestKey} 幂等防重并校验关联图片归属当前工作空间。
     */
    public ProductDetailResponse createProductDraft(
            Long siteId,
            SaveProductDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = request.getName().trim();
        String modelNo = request.getModelNo() == null ? "" : request.getModelNo().trim();
        String description = request.getDescription() == null ? "" : request.getDescription();
        String categoryName = request.getCategoryName() == null ? "" : request.getCategoryName().trim();
        List<String> normalizedTags = normalizeTags(request.getTags());
        List<ProductSpecItem> normalizedSpecs = normalizeSpecs(request.getSpecs());
        String requestKey = normalizeRequestKey(request.getRequestKey());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);

            if (requestKey != null) {
                SiteProduct existing = siteProductMapper.selectOne(
                        new LambdaQueryWrapper<SiteProduct>()
                                .eq(SiteProduct::getWorkspaceId, workspaceId)
                                .eq(SiteProduct::getSiteId, site.getId())
                                .eq(SiteProduct::getCreateRequestKey, requestKey)
                                .last("LIMIT 1")
                );
                if (existing != null) {
                    return toDetail(site, existing, false);
                }
            }

            List<StoredImageSnapshot> images = resolveOwnedImages(request.getImageAssetIds(), workspaceId);
            String slug = generateUniqueSlug(site.getId(), name, modelNo);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            SiteProduct product = new SiteProduct();
            product.setWorkspaceId(workspaceId);
            product.setSiteId(site.getId());
            product.setSlug(slug);
            product.setName(name);
            product.setModelNo(modelNo);
            product.setDescription(description);
            product.setCategoryName(categoryName);
            product.setTagsJson(writeJson(normalizedTags));
            product.setSpecsJson(writeJson(normalizedSpecs));
            product.setImagesJson(writeImagesJson(images));
            product.setPublishStatus(STATUS_DRAFT);
            product.setPublishedVersionNo(0);
            product.setPublishedSnapshotJson(null);
            product.setLastPublishedTime(null);
            product.setCreateRequestKey(requestKey);
            product.setVersion(0);
            product.setCreateUserId(principal.userId());
            product.setUpdateUserId(principal.userId());
            product.setCreateTime(now);
            product.setUpdateTime(now);
            product.setIsDeleted(0);
            siteProductMapper.insert(product);
            if (!categoryName.isEmpty()) {
                ensureCategoryExists(workspaceId, site.getId(), categoryName, 0, principal.userId());
            }

            log.info("创建产品草稿成功: workspaceId={}, siteId={}, productId={}, slug={}, images={}",
                    workspaceId, site.getId(), product.getId(), slug, images.size());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PRODUCT_CREATE",
                    site.getId(),
                    "SITE_PRODUCT",
                    String.valueOf(product.getId()),
                    Map.of("name", name, "modelNo", modelNo, "slug", slug)
            );
            return toDetail(site, product, true);
        });
    }

    /**
     * 更新产品草稿内容：校验站点与产品归属及草稿版本号，仅更新草稿字段，不影响线上已发布版本（Q6、Q48）。
     */
    public ProductDetailResponse updateProductDraft(
            Long siteId,
            Long productId,
            SaveProductDraftRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = request.getName().trim();
        String modelNo = request.getModelNo() == null ? "" : request.getModelNo().trim();
        String description = request.getDescription() == null ? "" : request.getDescription();
        String categoryName = request.getCategoryName() == null ? null : request.getCategoryName().trim();
        List<String> normalizedTags = request.getTags() == null ? null : normalizeTags(request.getTags());
        List<ProductSpecItem> normalizedSpecs = request.getSpecs() == null ? null : normalizeSpecs(request.getSpecs());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProduct product = siteProductMapper.selectOwnedForUpdate(productId, site.getId(), workspaceId);
            if (product == null) {
                throw BusinessException.notFound("产品不存在或无权访问");
            }

            int currentVersion = product.getVersion() == null ? 0 : product.getVersion();
            if (request.getExpectedVersion() != null && !request.getExpectedVersion().equals(currentVersion)) {
                throw BusinessException.conflict("该产品草稿已被更新，请刷新后重试");
            }

            List<StoredImageSnapshot> images = resolveOwnedImages(request.getImageAssetIds(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            product.setName(name);
            product.setModelNo(modelNo);
            product.setDescription(description);
            if (categoryName != null) {
                product.setCategoryName(categoryName);
                if (!categoryName.isEmpty()) {
                    ensureCategoryExists(workspaceId, site.getId(), categoryName, 0, principal.userId());
                }
            }
            if (normalizedTags != null) {
                product.setTagsJson(writeJson(normalizedTags));
            }
            if (normalizedSpecs != null) {
                product.setSpecsJson(writeJson(normalizedSpecs));
            }
            product.setImagesJson(writeImagesJson(images));
            product.setVersion(currentVersion + 1);
            product.setUpdateUserId(principal.userId());
            product.setUpdateTime(now);
            siteProductMapper.updateById(product);

            log.info("更新产品草稿成功: workspaceId={}, siteId={}, productId={}, version={}, images={}",
                    workspaceId, site.getId(), product.getId(), product.getVersion(), images.size());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PRODUCT_UPDATE",
                    site.getId(),
                    "SITE_PRODUCT",
                    String.valueOf(product.getId()),
                    Map.of("name", name, "modelNo", modelNo, "version", product.getVersion())
            );
            return toDetail(site, product, false);
        });
    }

    /**
     * 逻辑删除未发布的产品草稿（保留审计字段，禁止物理删除）。
     */
    public void deleteProductDraft(Long siteId, Long productId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteProduct product = siteProductMapper.selectOwnedForUpdate(productId, site.getId(), workspaceId);
            if (product == null) {
                throw BusinessException.notFound("产品不存在或无权访问");
            }
            if (STATUS_PUBLISHED.equals(product.getPublishStatus())) {
                throw BusinessException.conflict("已发布产品请先下架后再删除");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            product.setUpdateUserId(principal.userId());
            product.setUpdateTime(now);
            siteProductMapper.updateById(product);
            siteProductMapper.deleteById(product.getId());
            log.info("逻辑删除产品草稿: workspaceId={}, siteId={}, productId={}, userId={}",
                    workspaceId, site.getId(), product.getId(), principal.userId());
            auditLogService.recordIfImpersonating(
                    principal,
                    "PRODUCT_DELETE",
                    site.getId(),
                    "SITE_PRODUCT",
                    String.valueOf(product.getId()),
                    Map.of("name", product.getName())
            );
        });
    }

    private List<StoredImageSnapshot> resolveOwnedImages(List<Long> rawAssetIds, Long workspaceId) {
        if (rawAssetIds == null || rawAssetIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> orderedUniqueIds = new LinkedHashSet<>();
        for (Long id : rawAssetIds) {
            if (id != null) {
                orderedUniqueIds.add(id);
            }
        }
        if (orderedUniqueIds.isEmpty()) {
            return List.of();
        }

        List<MediaAsset> assets = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .in(MediaAsset::getId, orderedUniqueIds)
        );
        Map<Long, MediaAsset> byId = assets.stream()
                .collect(Collectors.toMap(MediaAsset::getId, Function.identity()));

        List<StoredImageSnapshot> snapshots = new ArrayList<>(orderedUniqueIds.size());
        for (Long assetId : orderedUniqueIds) {
            MediaAsset asset = byId.get(assetId);
            if (asset == null) {
                throw BusinessException.badRequest("存在无效或无权使用的图片素材，请重新上传后再保存");
            }
            snapshots.add(new StoredImageSnapshot(
                    String.valueOf(asset.getId()),
                    asset.getOriginalName(),
                    asset.getContentType(),
                    asset.getFileSizeBytes() == null ? 0L : asset.getFileSizeBytes()
            ));
        }
        return snapshots;
    }

    private String generateUniqueSlug(Long siteId, String name, String modelNo) {
        String source = (modelNo != null && !modelNo.isBlank()) ? (name + "-" + modelNo) : name;
        String base = source.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) {
            base = "product";
        }
        if (base.length() > 48) {
            base = base.substring(0, 48).replaceAll("-+$", "");
        }
        String candidate = base;
        for (int attempt = 0; attempt < 5; attempt++) {
            Long exists = siteProductMapper.selectCount(
                    new LambdaQueryWrapper<SiteProduct>()
                            .eq(SiteProduct::getSiteId, siteId)
                            .eq(SiteProduct::getSlug, candidate)
            );
            if (exists == null || exists == 0L) {
                return candidate;
            }
            candidate = base + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        return "prod-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private String writeImagesJson(List<StoredImageSnapshot> images) {
        return writeJson(images);
    }

    public String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化产品数据失败", ex);
        }
    }

    public List<String> readTagsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    public List<ProductSpecItem> readSpecsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    public List<String> normalizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> dedup = new LinkedHashSet<>();
        for (String tag : rawTags) {
            if (tag == null) continue;
            String t = tag.trim();
            if (!t.isEmpty()) {
                dedup.add(t.length() > 64 ? t.substring(0, 64) : t);
            }
        }
        return new ArrayList<>(dedup);
    }

    public List<ProductSpecItem> normalizeSpecs(List<ProductSpecItem> rawSpecs) {
        if (rawSpecs == null || rawSpecs.isEmpty()) {
            return List.of();
        }
        List<ProductSpecItem> result = new ArrayList<>();
        for (ProductSpecItem item : rawSpecs) {
            if (item == null) continue;
            String k = item.getName() == null ? "" : item.getName().trim();
            String v = item.getValue() == null ? "" : item.getValue().trim();
            if (!k.isEmpty()) {
                result.add(new ProductSpecItem(
                        k.length() > 120 ? k.substring(0, 120) : k,
                        v.length() > 500 ? v.substring(0, 500) : v
                ));
            }
        }
        return result;
    }

    public static String slugify(String raw) {
        if (raw == null || raw.isBlank()) {
            return "category";
        }
        String ascii = raw.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\u4e00-\\u9fa5]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (ascii.isEmpty()) {
            return "cat-" + Integer.toHexString(raw.hashCode());
        }
        return ascii.length() > 80 ? ascii.substring(0, 80) : ascii;
    }

    private List<StoredImageSnapshot> readImagesJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private ProductSummaryResponse toSummary(SiteProduct product) {
        List<StoredImageSnapshot> images = readImagesJson(product.getImagesJson());
        List<String> tags = readTagsJson(product.getTagsJson());
        List<ProductSpecItem> specs = readSpecsJson(product.getSpecsJson());
        ProductSummaryResponse summary = new ProductSummaryResponse();
        summary.setId(String.valueOf(product.getId()));
        summary.setSiteId(String.valueOf(product.getSiteId()));
        summary.setSlug(product.getSlug());
        summary.setName(product.getName());
        summary.setModelNo(product.getModelNo() == null ? "" : product.getModelNo());
        summary.setCategoryName(product.getCategoryName() == null ? "" : product.getCategoryName());
        summary.setTags(tags);
        summary.setSpecCount(specs.size());
        summary.setImageCount(images.size());
        if (!images.isEmpty()) {
            String coverId = images.get(0).assetId();
            summary.setCoverImageAssetId(coverId);
            summary.setCoverImageContentPath("/api/workspace/media/" + coverId + "/content");
        }
        summary.setPublishStatus(product.getPublishStatus());
        summary.setPublishedVersionNo(product.getPublishedVersionNo() == null ? 0 : product.getPublishedVersionNo());
        summary.setVersion(product.getVersion() == null ? 0 : product.getVersion());
        summary.setUpdateTime(product.getUpdateTime());
        return summary;
    }

    private ProductDetailResponse toDetail(Site site, SiteProduct product, boolean newlyCreated) {
        List<StoredImageSnapshot> images = readImagesJson(product.getImagesJson());
        List<ProductDetailResponse.ProductImageItem> imageItems = images.stream().map(img -> {
            ProductDetailResponse.ProductImageItem item = new ProductDetailResponse.ProductImageItem();
            item.setAssetId(img.assetId());
            item.setOriginalName(img.originalName());
            item.setContentType(img.contentType());
            item.setFileSizeBytes(img.fileSizeBytes());
            item.setContentPath("/api/workspace/media/" + img.assetId() + "/content");
            return item;
        }).toList();

        ProductDetailResponse detail = new ProductDetailResponse();
        detail.setId(String.valueOf(product.getId()));
        detail.setSiteId(String.valueOf(site.getId()));
        detail.setSiteName(site.getName());
        detail.setTestDomain(site.getTestDomain());
        detail.setThemeConfigJson(site.getThemeConfigJson());
        detail.setSlug(product.getSlug());
        detail.setName(product.getName());
        detail.setModelNo(product.getModelNo() == null ? "" : product.getModelNo());
        detail.setDescription(product.getDescription() == null ? "" : product.getDescription());
        detail.setCategoryName(product.getCategoryName() == null ? "" : product.getCategoryName());
        detail.setTags(readTagsJson(product.getTagsJson()));
        detail.setSpecs(readSpecsJson(product.getSpecsJson()));
        detail.setImages(imageItems);
        detail.setPublishStatus(product.getPublishStatus());
        detail.setPublishedVersionNo(product.getPublishedVersionNo() == null ? 0 : product.getPublishedVersionNo());
        detail.setVersion(product.getVersion() == null ? 0 : product.getVersion());
        detail.setNewlyCreated(newlyCreated);
        detail.setLastPublishedTime(product.getLastPublishedTime());
        detail.setCreateTime(product.getCreateTime());
        detail.setUpdateTime(product.getUpdateTime());
        return detail;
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

    private SiteProduct findOwnedProduct(Long productId, Long siteId, Long workspaceId) {
        SiteProduct product = siteProductMapper.selectOne(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getId, productId)
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (product == null) {
            throw BusinessException.notFound("产品不存在或无权访问");
        }
        return product;
    }

    private String normalizeRequestKey(String rawKey) {
        if (rawKey == null) {
            return null;
        }
        String trimmed = rawKey.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record StoredImageSnapshot(
            String assetId,
            String originalName,
            String contentType,
            long fileSizeBytes
    ) {
    }
}
