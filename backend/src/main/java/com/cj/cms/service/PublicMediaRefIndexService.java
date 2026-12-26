package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.SitePublicMediaRef;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.mapper.SitePublicMediaRefMapper;
import com.cj.cms.storage.MediaStorageGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 站点公开媒体有效发布引用索引维护、存量分批回填与切换前差异对账服务（Issue #75）。
 * 1. 所有产品/文章的发布、回退、替换、下架、删除均在同一事务内精确维护 {@code site_public_media_ref}；
 * 2. 公开图片鉴权不再全量扫描全站产品/文章快照，改为 O(1) 索引查询；
 * 3. 支持 {@code cj.media.use-ref-index=false} 一键回退旧读路径，保留数据且不放宽授权。
 */
@Service
public class PublicMediaRefIndexService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PublicMediaRefIndexService.class);
    public static final String SOURCE_PRODUCT = "PRODUCT";
    public static final String SOURCE_ARTICLE = "ARTICLE";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SitePublicMediaRefMapper refMapper;
    private final SiteProductMapper productMapper;
    private final SiteArticleMapper articleMapper;
    private final MediaStorageGateway mediaStorageGateway;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    @Value("${cj.media.use-ref-index:true}")
    private boolean useRefIndex;

    public PublicMediaRefIndexService(
            SitePublicMediaRefMapper refMapper,
            SiteProductMapper productMapper,
            SiteArticleMapper articleMapper,
            MediaStorageGateway mediaStorageGateway,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.refMapper = refMapper;
        this.productMapper = productMapper;
        this.articleMapper = articleMapper;
        this.mediaStorageGateway = mediaStorageGateway;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /** 是否启用公开图片引用索引读路径（可配置回退，#75） */
    public boolean isUseRefIndex() {
        return useRefIndex;
    }

    /**
     * 启动时若索引表尚无数据但存量库已有已发布产品或文章，自动执行一次幂等分批回填。
     */
    @Override
    public void run(ApplicationArguments args) {
        Long refCount = refMapper.selectCount(null);
        if (refCount != null && refCount > 0L) {
            return;
        }
        Long pubProd = productMapper.selectCount(
                new LambdaQueryWrapper<SiteProduct>().eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
        );
        Long pubArt = articleMapper.selectCount(
                new LambdaQueryWrapper<SiteArticle>().eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
        );
        if ((pubProd != null && pubProd > 0L) || (pubArt != null && pubArt > 0L)) {
            Map<String, Object> result = backfillAll(200);
            log.info("启动自动回填公开媒体引用索引完成: {}", result);
        }
    }

    /**
     * O(1) 索引判断指定素材在指定站点是否存在有效已发布引用（绝不使用字符串包含匹配）。
     */
    public boolean isAssetPublishedOnSite(Long siteId, Long assetId) {
        if (siteId == null || assetId == null) {
            return false;
        }
        return refMapper.countActiveRef(siteId, assetId) > 0L;
    }

    /**
     * 随产品发布/回退/下架/删除事务同步维护索引。
     */
    public void syncProductFromEntity(SiteProduct product, Long operatorUserId) {
        if (product == null || product.getId() == null) {
            return;
        }
        if (!STATUS_PUBLISHED.equals(product.getPublishStatus())
                || product.getPublishedSnapshotJson() == null
                || product.getPublishedSnapshotJson().isBlank()) {
            clearSourceRefs(product.getSiteId(), SOURCE_PRODUCT, product.getId(), operatorUserId);
            return;
        }
        Set<Long> assetIds = extractProductSnapshotAssetIds(product.getPublishedSnapshotJson());
        int versionNo = product.getPublishedVersionNo() == null ? 1 : product.getPublishedVersionNo();
        syncSourceRefs(product.getWorkspaceId(), product.getSiteId(), SOURCE_PRODUCT, product.getId(), versionNo, assetIds, operatorUserId);
    }

    /**
     * 随文章发布/回退/下架/删除事务同步维护索引。
     */
    public void syncArticleFromEntity(SiteArticle article, Long operatorUserId) {
        if (article == null || article.getId() == null) {
            return;
        }
        if (!STATUS_PUBLISHED.equals(article.getPublishStatus())
                || article.getPublishedSnapshotJson() == null
                || article.getPublishedSnapshotJson().isBlank()) {
            clearSourceRefs(article.getSiteId(), SOURCE_ARTICLE, article.getId(), operatorUserId);
            return;
        }
        Set<Long> assetIds = extractArticleSnapshotAssetIds(article.getPublishedSnapshotJson());
        int versionNo = article.getPublishedVersionNo() == null ? 1 : article.getPublishedVersionNo();
        syncSourceRefs(article.getWorkspaceId(), article.getSiteId(), SOURCE_ARTICLE, article.getId(), versionNo, assetIds, operatorUserId);
    }

    /**
     * 精确增量同步某来源的有效素材引用（仅逻辑删除失效引用、插入新增引用，严格幂等）。
     */
    public void syncSourceRefs(
            Long workspaceId,
            Long siteId,
            String sourceType,
            Long sourceId,
            int publishedVersionNo,
            Collection<Long> desiredAssetIds,
            Long operatorUserId
    ) {
        Set<Long> targetSet = new LinkedHashSet<>();
        if (desiredAssetIds != null) {
            for (Long id : desiredAssetIds) {
                if (id != null && id > 0L) {
                    targetSet.add(id);
                }
            }
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        long opId = operatorUserId == null ? 0L : operatorUserId;

        List<SitePublicMediaRef> existing = refMapper.selectList(
                new LambdaQueryWrapper<SitePublicMediaRef>()
                        .eq(SitePublicMediaRef::getSiteId, siteId)
                        .eq(SitePublicMediaRef::getSourceType, sourceType)
                        .eq(SitePublicMediaRef::getSourceId, sourceId)
        );

        Set<Long> keptAssetIds = new LinkedHashSet<>();
        Set<Long> removedAssetIds = new LinkedHashSet<>();
        for (SitePublicMediaRef row : existing) {
            if (!targetSet.contains(row.getAssetId())) {
                row.setUpdateUserId(opId);
                row.setUpdateTime(now);
                refMapper.updateById(row);
                refMapper.deleteById(row.getId()); // 逻辑删除 is_deleted=1
                removedAssetIds.add(row.getAssetId());
            } else {
                keptAssetIds.add(row.getAssetId());
                if (row.getPublishedVersionNo() == null || row.getPublishedVersionNo() != publishedVersionNo) {
                    row.setPublishedVersionNo(publishedVersionNo);
                    row.setUpdateUserId(opId);
                    row.setUpdateTime(now);
                    refMapper.updateById(row);
                }
            }
        }

        // 若某素材在该站点下已无任何有效公开引用，立即撤销其独立公开展示桶中的对象（#78）
        for (Long removedAssetId : removedAssetIds) {
            if (!isAssetPublishedOnSite(siteId, removedAssetId)) {
                mediaStorageGateway.revokePublishedDisplayForSiteAsset(workspaceId, siteId, removedAssetId);
            }
        }

        for (Long assetId : targetSet) {
            if (keptAssetIds.contains(assetId)) {
                continue;
            }
            SitePublicMediaRef insert = new SitePublicMediaRef();
            insert.setWorkspaceId(workspaceId);
            insert.setSiteId(siteId);
            insert.setAssetId(assetId);
            insert.setSourceType(sourceType);
            insert.setSourceId(sourceId);
            insert.setPublishedVersionNo(publishedVersionNo);
            insert.setCreateUserId(opId);
            insert.setUpdateUserId(opId);
            insert.setCreateTime(now);
            insert.setUpdateTime(now);
            insert.setIsDeleted(0);
            refMapper.insert(insert);
        }
    }

    /**
     * 逻辑清除指定来源的全部公开引用（用于下架或删除）。
     */
    public void clearSourceRefs(Long siteId, String sourceType, Long sourceId, Long operatorUserId) {
        if (siteId == null || sourceId == null) {
            return;
        }
        syncSourceRefs(0L, siteId, sourceType, sourceId, 0, List.of(), operatorUserId);
    }

    /**
     * 存量分批断点可重跑回填：按主键游标分批扫描全部已发布产品与文章快照并同步索引（#75）。
     */
    public Map<String, Object> backfillAll(int batchSize) {
        int safeBatch = Math.max(50, Math.min(1000, batchSize));
        int processedProducts = 0;
        int processedArticles = 0;

        Long lastProductId = 0L;
        while (true) {
            List<SiteProduct> chunk = productMapper.selectList(
                    new LambdaQueryWrapper<SiteProduct>()
                            .gt(SiteProduct::getId, lastProductId)
                            .orderByAsc(SiteProduct::getId)
                            .last("LIMIT " + safeBatch)
            );
            if (chunk.isEmpty()) break;
            transactionTemplate.executeWithoutResult(status -> {
                for (SiteProduct p : chunk) {
                    // 并发版本核对：事务内按最新实体状态同步
                    SiteProduct latest = productMapper.selectById(p.getId());
                    if (latest != null) {
                        syncProductFromEntity(latest, 0L);
                    }
                }
            });
            processedProducts += chunk.size();
            lastProductId = chunk.get(chunk.size() - 1).getId();
        }

        Long lastArticleId = 0L;
        while (true) {
            List<SiteArticle> chunk = articleMapper.selectList(
                    new LambdaQueryWrapper<SiteArticle>()
                            .gt(SiteArticle::getId, lastArticleId)
                            .orderByAsc(SiteArticle::getId)
                            .last("LIMIT " + safeBatch)
            );
            if (chunk.isEmpty()) break;
            transactionTemplate.executeWithoutResult(status -> {
                for (SiteArticle a : chunk) {
                    SiteArticle latest = articleMapper.selectById(a.getId());
                    if (latest != null) {
                        syncArticleFromEntity(latest, 0L);
                    }
                }
            });
            processedArticles += chunk.size();
            lastArticleId = chunk.get(chunk.size() - 1).getId();
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("processedProducts", processedProducts);
        summary.put("processedArticles", processedArticles);
        summary.put("batchSize", safeBatch);
        return summary;
    }

    /**
     * 切换前差异对账：精确比对指定站点（或全平台）快照应有引用集合与索引表实际引用集合（#75）。
     */
    public Map<String, Object> reconcileParity(Long siteId) {
        Set<String> expected = new LinkedHashSet<>();

        LambdaQueryWrapper<SiteProduct> pq = new LambdaQueryWrapper<SiteProduct>()
                .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
                .isNotNull(SiteProduct::getPublishedSnapshotJson);
        if (siteId != null) pq.eq(SiteProduct::getSiteId, siteId);
        for (SiteProduct p : productMapper.selectList(pq)) {
            for (Long assetId : extractProductSnapshotAssetIds(p.getPublishedSnapshotJson())) {
                expected.add(p.getSiteId() + ":" + SOURCE_PRODUCT + ":" + p.getId() + ":" + assetId);
            }
        }

        LambdaQueryWrapper<SiteArticle> aq = new LambdaQueryWrapper<SiteArticle>()
                .eq(SiteArticle::getPublishStatus, STATUS_PUBLISHED)
                .isNotNull(SiteArticle::getPublishedSnapshotJson);
        if (siteId != null) aq.eq(SiteArticle::getSiteId, siteId);
        for (SiteArticle a : articleMapper.selectList(aq)) {
            for (Long assetId : extractArticleSnapshotAssetIds(a.getPublishedSnapshotJson())) {
                expected.add(a.getSiteId() + ":" + SOURCE_ARTICLE + ":" + a.getId() + ":" + assetId);
            }
        }

        LambdaQueryWrapper<SitePublicMediaRef> rq = new LambdaQueryWrapper<>();
        if (siteId != null) rq.eq(SitePublicMediaRef::getSiteId, siteId);
        Set<String> actual = new LinkedHashSet<>();
        for (SitePublicMediaRef r : refMapper.selectList(rq)) {
            actual.add(r.getSiteId() + ":" + r.getSourceType() + ":" + r.getSourceId() + ":" + r.getAssetId());
        }

        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(actual);
        Set<String> extra = new LinkedHashSet<>(actual);
        extra.removeAll(expected);

        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("siteId", siteId == null ? "ALL" : String.valueOf(siteId));
        diff.put("expectedCount", expected.size());
        diff.put("indexedCount", actual.size());
        diff.put("missingCount", missing.size());
        diff.put("extraCount", extra.size());
        diff.put("inSync", missing.isEmpty() && extra.isEmpty());
        return diff;
    }

    /** 结构化解析产品发布快照 JSON 中的素材 ID 集合（绝不做字符串包含匹配） */
    public Set<Long> extractProductSnapshotAssetIds(String snapshotJson) {
        Set<Long> ids = new LinkedHashSet<>();
        if (snapshotJson == null || snapshotJson.isBlank()) return ids;
        try {
            JsonNode root = objectMapper.readTree(snapshotJson);
            JsonNode images = root.path("images");
            if (images.isArray()) {
                for (JsonNode img : images) {
                    parseAndAddLong(ids, img.path("assetId").asText(""));
                }
            }
        } catch (Exception ex) {
            log.warn("解析产品发布快照图片引用失败: {}", ex.getMessage());
        }
        return ids;
    }

    /** 结构化解析文章发布快照 JSON 中的封面与正文素材 ID 集合（绝不做字符串包含匹配） */
    public Set<Long> extractArticleSnapshotAssetIds(String snapshotJson) {
        Set<Long> ids = new LinkedHashSet<>();
        if (snapshotJson == null || snapshotJson.isBlank()) return ids;
        try {
            JsonNode root = objectMapper.readTree(snapshotJson);
            parseAndAddLong(ids, root.path("coverImageAssetId").asText(""));
            JsonNode bodyIds = root.path("bodyMediaAssetIds");
            if (bodyIds.isArray()) {
                for (JsonNode n : bodyIds) {
                    parseAndAddLong(ids, n.asText(""));
                }
            }
        } catch (Exception ex) {
            log.warn("解析文章发布快照图片引用失败: {}", ex.getMessage());
        }
        return ids;
    }

    private void parseAndAddLong(Set<Long> out, String raw) {
        if (raw == null || raw.isBlank()) return;
        try {
            long val = Long.parseLong(raw.trim());
            if (val > 0L) out.add(val);
        } catch (NumberFormatException ignored) {
        }
    }
}
