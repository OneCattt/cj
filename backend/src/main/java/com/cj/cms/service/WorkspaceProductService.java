package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ProductDetailResponse;
import com.cj.cms.dto.ProductSummaryResponse;
import com.cj.cms.dto.SaveProductDraftRequest;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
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
    private final MediaAssetMapper mediaAssetMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceProductService(
            SiteMapper siteMapper,
            SiteProductMapper siteProductMapper,
            MediaAssetMapper mediaAssetMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteProductMapper = siteProductMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询指定站点下的产品草稿列表（仅当前工作空间可见）。
     */
    public List<ProductSummaryResponse> listProducts(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteProduct> products = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getWorkspaceId, workspaceId)
                        .eq(SiteProduct::getSiteId, site.getId())
                        .orderByDesc(SiteProduct::getUpdateTime)
                        .orderByDesc(SiteProduct::getId)
        );
        return products.stream().map(this::toSummary).toList();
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
        try {
            return objectMapper.writeValueAsString(images);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化产品图片失败", ex);
        }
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
        ProductSummaryResponse summary = new ProductSummaryResponse();
        summary.setId(String.valueOf(product.getId()));
        summary.setSiteId(String.valueOf(product.getSiteId()));
        summary.setSlug(product.getSlug());
        summary.setName(product.getName());
        summary.setModelNo(product.getModelNo() == null ? "" : product.getModelNo());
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
