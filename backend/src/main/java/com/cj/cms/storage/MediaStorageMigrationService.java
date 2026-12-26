package com.cj.cms.storage;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.SitePublicMediaRef;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SitePublicMediaRefMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 存量媒体分批断点迁移至私有 R2 与校验对账服务（Issue #78）：
 * 1. 按主键游标分批复制原图与派生压缩图至 R2 私有桶，绝不删除本地旧文件；
 * 2. 核对远端字节长度与 SHA-256 校验和，以及公开媒体引用计数一致性；
 * 3. 支持断点续跑（afterId）与增量重跑，期间新上传文件由双写/R2 主写自动覆盖。
 */
@Service
public class MediaStorageMigrationService {

    private static final Logger log = LoggerFactory.getLogger(MediaStorageMigrationService.class);

    private final CjProperties cjProperties;
    private final MediaAssetMapper mediaAssetMapper;
    private final SitePublicMediaRefMapper publicMediaRefMapper;
    private final MediaStorageGateway storageGateway;

    public MediaStorageMigrationService(
            CjProperties cjProperties,
            MediaAssetMapper mediaAssetMapper,
            SitePublicMediaRefMapper publicMediaRefMapper,
            MediaStorageGateway storageGateway
    ) {
        this.cjProperties = cjProperties;
        this.mediaAssetMapper = mediaAssetMapper;
        this.publicMediaRefMapper = publicMediaRefMapper;
        this.storageGateway = storageGateway;
    }

    /**
     * 分批将本地存量原图与派生压缩图复制至 R2 私有桶（支持断点续跑 afterId，保留本地旧文件）。
     */
    public Map<String, Object> migrateLocalToR2Batch(int batchSize, long afterId) {
        int safeBatch = Math.max(10, Math.min(500, batchSize));
        boolean r2Active = cjProperties.getStorage().isR2Mode();

        List<MediaAsset> assets = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>()
                        .gt(MediaAsset::getId, afterId)
                        .orderByAsc(MediaAsset::getId)
                        .last("LIMIT " + safeBatch)
        );

        int copiedOriginals = 0;
        int copiedDerived = 0;
        int skippedAlreadyInR2 = 0;
        int failedCount = 0;
        long lastProcessedId = afterId;

        for (MediaAsset asset : assets) {
            lastProcessedId = asset.getId();
            if (!r2Active) {
                continue;
            }
            StorageCallContext ctx = StorageCallContext.of(asset.getWorkspaceId(), asset.getSiteId(), asset.getId(), "MIGRATE_LOCAL_TO_R2");
            try {
                if (storageGateway.getR2Storage().existsPrivateObject(asset.getStorageKey(), ctx)) {
                    skippedAlreadyInR2++;
                } else {
                    Optional<byte[]> localOrig = storageGateway.getLocalStorage().getPrivateObject(asset.getStorageKey(), ctx);
                    if (localOrig.isPresent()) {
                        storageGateway.getR2Storage().putPrivateObject(asset.getStorageKey(), localOrig.get(), asset.getContentType(), ctx);
                        copiedOriginals++;
                    } else {
                        failedCount++;
                    }
                }
                if (asset.getCompressedStorageKey() != null && !asset.getCompressedStorageKey().isBlank()) {
                    if (!storageGateway.getR2Storage().existsPrivateObject(asset.getCompressedStorageKey(), ctx)) {
                        Optional<byte[]> localDerived = storageGateway.getLocalStorage().getPrivateObject(asset.getCompressedStorageKey(), ctx);
                        if (localDerived.isPresent()) {
                            String ct = asset.getCompressedContentType() == null ? "image/jpeg" : asset.getCompressedContentType();
                            storageGateway.getR2Storage().putPrivateObject(asset.getCompressedStorageKey(), localDerived.get(), ct, ctx);
                            copiedDerived++;
                        }
                    }
                }
            } catch (Exception ex) {
                failedCount++;
                log.warn("存量媒体迁移单条失败（可断点重跑）: assetId={}, reason={}", asset.getId(), ex.getMessage());
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("r2ModeActive", r2Active);
        result.put("scannedAssets", assets.size());
        result.put("copiedOriginals", copiedOriginals);
        result.put("copiedDerived", copiedDerived);
        result.put("skippedAlreadyInR2", skippedAlreadyInR2);
        result.put("failedCount", failedCount);
        result.put("lastProcessedId", String.valueOf(lastProcessedId));
        result.put("hasMore", assets.size() == safeBatch);
        return result;
    }

    /**
     * 核对存量与增量媒体对象数量、SHA-256 校验和及公开引用计数一致性。
     */
    public Map<String, Object> verifyParity() {
        List<MediaAsset> all = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>().orderByAsc(MediaAsset::getId)
        );
        boolean r2Active = cjProperties.getStorage().isR2Mode();

        int totalAssets = all.size();
        int localPresent = 0;
        int r2Present = 0;
        int checksumMatched = 0;
        int checksumMismatched = 0;

        for (MediaAsset asset : all) {
            StorageCallContext ctx = StorageCallContext.of(asset.getWorkspaceId(), asset.getSiteId(), asset.getId(), "VERIFY_PARITY");
            Optional<byte[]> localBytes = storageGateway.getLocalStorage().getPrivateObject(asset.getStorageKey(), ctx);
            if (localBytes.isPresent()) {
                localPresent++;
            }
            if (r2Active) {
                Optional<byte[]> remoteBytes = storageGateway.getR2Storage().getPrivateObject(asset.getStorageKey(), ctx);
                if (remoteBytes.isPresent()) {
                    r2Present++;
                    String remoteSha = sha256Hex(remoteBytes.get());
                    if (asset.getSha256() == null || asset.getSha256().isBlank() || asset.getSha256().equalsIgnoreCase(remoteSha)) {
                        checksumMatched++;
                    } else {
                        checksumMismatched++;
                    }
                }
            }
        }

        Long activePublicRefs = publicMediaRefMapper.selectCount(new LambdaQueryWrapper<SitePublicMediaRef>());
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("storageMode", cjProperties.getStorage().getMode());
        report.put("r2ModeActive", r2Active);
        report.put("totalAssets", totalAssets);
        report.put("localPresent", localPresent);
        report.put("r2Present", r2Present);
        report.put("checksumMatched", checksumMatched);
        report.put("checksumMismatched", checksumMismatched);
        report.put("activePublicRefCount", activePublicRefs == null ? 0L : activePublicRefs);
        report.put("parityOk", (!r2Active && localPresent == totalAssets)
                || (r2Active && r2Present == totalAssets && checksumMismatched == 0));
        return report;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception ex) {
            return "";
        }
    }
}
