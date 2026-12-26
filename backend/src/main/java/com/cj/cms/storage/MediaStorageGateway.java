package com.cj.cms.storage;

import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 媒体存储路由网关（Issue #78）：
 * 1. 统一隔离 local 与 r2 私有对象读写；
 * 2. r2 模式下默认双写本地副本（dualWriteLocalOnR2=true），保证随时切回 local 模式后新上传图片仍立即可读，且 R2 写入失败时自动回滚本地文件；
 * 3. 管理已发布展示图在独立公开展示桶中的不可变版本键（published/site-{siteId}/asset-{assetId}/v-{hash}.{ext}），
 *    在撤图、版本替换、站点停服或域名换绑时立即删除公开展示对象，且仅在已落实失效保障且属于试点站点时签发 CDN 重定向。
 */
@Service
public class MediaStorageGateway {

    private static final Logger log = LoggerFactory.getLogger(MediaStorageGateway.class);

    private final CjProperties cjProperties;
    private final LocalMediaObjectStorage localStorage;
    private final R2S3MediaObjectStorage r2Storage;

    /** 追踪每个 (siteId, assetId) 当前已发布至公开展示桶的对象键，供撤图/版本替换/停服时精准清理 */
    private final ConcurrentHashMap<String, Set<String>> publishedKeysBySiteAsset = new ConcurrentHashMap<>();

    public MediaStorageGateway(
            CjProperties cjProperties,
            LocalMediaObjectStorage localStorage,
            R2S3MediaObjectStorage r2Storage
    ) {
        this.cjProperties = cjProperties;
        this.localStorage = localStorage;
        this.r2Storage = r2Storage;
    }

    /** 写入私有对象（原图或派生草稿图，永不写入公开展示桶） */
    public void writePrivate(String key, byte[] bytes, String contentType, StorageCallContext ctx) {
        CjProperties.Storage cfg = cjProperties.getStorage();
        if (!cfg.isR2Mode()) {
            localStorage.putPrivateObject(key, bytes, contentType, ctx);
            return;
        }
        // R2 模式：先写 R2 私有桶（含超时/重试/失败抛错）；成功后再按配置同步写本地备份确保切回 local 可读
        r2Storage.putPrivateObject(key, bytes, contentType, ctx);
        if (cfg.isDualWriteLocalOnR2()) {
            try {
                localStorage.putPrivateObject(key, bytes, contentType, ctx);
            } catch (RuntimeException ex) {
                log.warn("R2 写入成功但本地双写副本失败（不影响主存储）: key={}, reason={}", key, ex.getMessage());
            }
        }
    }

    /** 读取私有对象（R2 模式下优先读 R2，存量未迁移对象平滑回落本地读取，绝不报错断图） */
    public Optional<byte[]> readPrivate(String key, StorageCallContext ctx) {
        if (!cjProperties.getStorage().isR2Mode()) {
            return localStorage.getPrivateObject(key, ctx);
        }
        try {
            Optional<byte[]> remote = r2Storage.getPrivateObject(key, ctx);
            if (remote.isPresent()) {
                return remote;
            }
        } catch (RuntimeException ex) {
            log.warn("读取 R2 私有对象异常，尝试回落本地副本: key={}, reason={}", key, ex.getMessage());
        }
        return localStorage.getPrivateObject(key, ctx);
    }

    /** 删除私有对象（用于上传失败回滚清理） */
    public void deletePrivateQuietly(String key, StorageCallContext ctx) {
        if (key == null || key.isBlank()) {
            return;
        }
        localStorage.deletePrivateObject(key, ctx);
        if (cjProperties.getStorage().isR2Mode()) {
            try {
                r2Storage.deletePrivateObject(key, ctx);
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * 校验全部前提后，解析可安全经 CDN 分发的已发布展示图 URL：
     * - 必须处于 r2 模式 + 已配置 cdnBaseUrl + cdnRevocationGuaranteed=true + 站点在试点名单；
     * - 仅将派生展示图写入独立公开展示桶的不可变版本键（绝不暴露私有原图桶）；
     * - 若不满足任一条件或 R2 写入失败，返回 Optional.empty()，调用方继续受控回源（绝不回退为无鉴权公开链接）。
     */
    public Optional<String> resolveVerifiedPublicCdnUrl(
            Site site,
            MediaAsset asset,
            byte[] displayBytes,
            String contentType,
            String variantTag
    ) {
        CjProperties.Storage cfg = cjProperties.getStorage();
        if (!cfg.isR2Mode()
                || cfg.getCdnBaseUrl() == null
                || cfg.getCdnBaseUrl().isBlank()
                || !cfg.isCdnRevocationGuaranteed()
                || !cfg.isSiteInCdnPilot(site.getId())) {
            return Optional.empty();
        }
        String ext = extensionForContentType(contentType);
        String displayKey = buildImmutablePublishedDisplayKey(site.getId(), asset.getId(), variantTag, displayBytes);
        String fullKey = displayKey + "." + ext;
        String mapKey = siteAssetKey(site.getId(), asset.getId());
        Set<String> tracked = publishedKeysBySiteAsset.computeIfAbsent(mapKey, k -> ConcurrentHashMap.newKeySet());

        if (!tracked.contains(fullKey)) {
            StorageCallContext ctx = StorageCallContext.of(site.getWorkspaceId(), site.getId(), asset.getId(), "PUBLISH_DISPLAY_VARIANT");
            try {
                // 先删除该 (siteId, assetId) 的旧版本公开展示对象，防止旧版本 URL 继续可读
                for (String staleKey : Set.copyOf(tracked)) {
                    if (!staleKey.equals(fullKey)) {
                        r2Storage.deletePublicDisplayObject(staleKey, ctx);
                        tracked.remove(staleKey);
                    }
                }
                r2Storage.putPublicDisplayObject(fullKey, displayBytes, contentType, ctx);
                tracked.add(fullKey);
            } catch (RuntimeException ex) {
                log.warn("发布展示图至公开桶失败，自动保持受控回源: siteId={}, assetId={}, reason={}",
                        site.getId(), asset.getId(), ex.getMessage());
                return Optional.empty();
            }
        }
        String base = cfg.getCdnBaseUrl().replaceAll("/+$", "");
        return Optional.of(base + "/" + fullKey);
    }

    /** 撤销指定站点下某素材的所有已发布展示图版本（撤图、下架、版本替换时调用） */
    public void revokePublishedDisplayForSiteAsset(Long workspaceId, Long siteId, Long assetId) {
        if (siteId == null || assetId == null) {
            return;
        }
        String mapKey = siteAssetKey(siteId, assetId);
        Set<String> keys = publishedKeysBySiteAsset.remove(mapKey);
        if (keys == null || keys.isEmpty() || !cjProperties.getStorage().isR2Mode()) {
            return;
        }
        StorageCallContext ctx = StorageCallContext.of(workspaceId, siteId, assetId, "REVOKE_DISPLAY_VARIANT");
        for (String key : keys) {
            try {
                r2Storage.deletePublicDisplayObject(key, ctx);
            } catch (Exception ex) {
                log.warn("清理已发布展示图对象失败: siteId={}, assetId={}, key={}, reason={}", siteId, assetId, key, ex.getMessage());
            }
        }
    }

    /** 撤销指定站点全部已发布展示图（站点停服、到期回收或域名换绑时调用） */
    public int revokeAllPublishedDisplayForSite(Long workspaceId, Long siteId) {
        if (siteId == null) {
            return 0;
        }
        String prefix = siteId + ":";
        int revoked = 0;
        for (String mapKey : Set.copyOf(publishedKeysBySiteAsset.keySet())) {
            if (mapKey.startsWith(prefix)) {
                Set<String> keys = publishedKeysBySiteAsset.remove(mapKey);
                if (keys != null && cjProperties.getStorage().isR2Mode()) {
                    Long assetId = parseAssetId(mapKey);
                    StorageCallContext ctx = StorageCallContext.of(workspaceId, siteId, assetId, "REVOKE_SITE_DISPLAY");
                    for (String k : keys) {
                        try {
                            r2Storage.deletePublicDisplayObject(k, ctx);
                            revoked++;
                        } catch (Exception ex) {
                            log.warn("停服清理展示图失败: siteId={}, key={}, reason={}", siteId, k, ex.getMessage());
                        }
                    }
                }
            }
        }
        return revoked;
    }

    /** 撤销某素材在全部站点下的旧展示图版本（裁切或替换展示图后立即失效旧版本） */
    public void revokePublishedDisplayForAssetAcrossSites(Long workspaceId, Long assetId) {
        if (assetId == null) {
            return;
        }
        String suffix = ":" + assetId;
        for (String mapKey : Set.copyOf(publishedKeysBySiteAsset.keySet())) {
            if (mapKey.endsWith(suffix)) {
                Long siteId = parseSiteId(mapKey);
                revokePublishedDisplayForSiteAsset(workspaceId, siteId, assetId);
            }
        }
    }

    public LocalMediaObjectStorage getLocalStorage() {
        return localStorage;
    }

    public R2S3MediaObjectStorage getR2Storage() {
        return r2Storage;
    }

    public static String buildImmutablePublishedDisplayKey(Long siteId, Long assetId, String variantTag, byte[] bytes) {
        String digest = sha256Short(siteId + ":" + assetId + ":" + variantTag, bytes);
        return "published/site-" + siteId + "/asset-" + assetId + "/v-" + digest;
    }

    private static String siteAssetKey(Long siteId, Long assetId) {
        return siteId + ":" + assetId;
    }

    private static Long parseSiteId(String mapKey) {
        try {
            return Long.parseLong(mapKey.substring(0, mapKey.indexOf(':')));
        } catch (Exception ex) {
            return null;
        }
    }

    private static Long parseAssetId(String mapKey) {
        try {
            return Long.parseLong(mapKey.substring(mapKey.indexOf(':') + 1));
        } catch (Exception ex) {
            return null;
        }
    }

    private static String extensionForContentType(String contentType) {
        if (contentType == null) return "jpg";
        String lower = contentType.toLowerCase();
        if (lower.contains("png")) return "png";
        if (lower.contains("webp")) return "webp";
        if (lower.contains("gif")) return "gif";
        return "jpg";
    }

    private static String sha256Short(String prefix, byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(prefix.getBytes(StandardCharsets.UTF_8));
            md.update((byte) ':');
            if (bytes != null) {
                md.update(bytes);
            }
            return HexFormat.of().formatHex(md.digest()).substring(0, 16);
        } catch (Exception ex) {
            return "v0";
        }
    }
}
