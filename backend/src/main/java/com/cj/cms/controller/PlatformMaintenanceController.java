package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.service.PublicMediaRefIndexService;
import com.cj.cms.storage.MediaStorageGateway;
import com.cj.cms.storage.MediaStorageMigrationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台端运维与数据对账接口（存量索引分批回填、差异核对、R2 断点迁移与公开展示图清理，Issues #75、#78）。
 */
@RestController
@RequestMapping("/api/platform/maintenance")
public class PlatformMaintenanceController {

    private final PublicMediaRefIndexService mediaRefIndexService;
    private final MediaStorageMigrationService mediaStorageMigrationService;
    private final MediaStorageGateway mediaStorageGateway;

    public PlatformMaintenanceController(
            PublicMediaRefIndexService mediaRefIndexService,
            MediaStorageMigrationService mediaStorageMigrationService,
            MediaStorageGateway mediaStorageGateway
    ) {
        this.mediaRefIndexService = mediaRefIndexService;
        this.mediaStorageMigrationService = mediaStorageMigrationService;
        this.mediaStorageGateway = mediaStorageGateway;
    }

    /** #75：分批断点可重跑回填公开媒体有效发布引用索引 */
    @PostMapping("/media-ref-index/rebuild")
    public ApiResponse<Map<String, Object>> rebuildMediaRefIndex(
            @RequestParam(defaultValue = "200") int batchSize
    ) {
        return ApiResponse.ok("公开媒体引用索引回填完成", mediaRefIndexService.backfillAll(batchSize));
    }

    /** #75：切换前差异对账（核对快照应有引用与索引表实际引用一致） */
    @GetMapping("/media-ref-index/reconcile")
    public ApiResponse<Map<String, Object>> reconcileMediaRefIndex(
            @RequestParam(required = false) Long siteId
    ) {
        return ApiResponse.ok(mediaRefIndexService.reconcileParity(siteId));
    }

    /** #78：分批断点复制存量本地媒体至私有 R2 桶（保留本地旧文件） */
    @PostMapping("/media-storage/migrate")
    public ApiResponse<Map<String, Object>> migrateMediaStorage(
            @RequestParam(defaultValue = "100") int batchSize,
            @RequestParam(defaultValue = "0") long afterId
    ) {
        return ApiResponse.ok("媒体对象分批迁移批次完成", mediaStorageMigrationService.migrateLocalToR2Batch(batchSize, afterId));
    }

    /** #78：核对媒体存储数量、SHA-256 校验和与公开引用一致性 */
    @GetMapping("/media-storage/verify")
    public ApiResponse<Map<String, Object>> verifyMediaStorageParity() {
        return ApiResponse.ok(mediaStorageMigrationService.verifyParity());
    }

    /** #78：立即清理指定站点在公开展示桶中的全部展示图对象 */
    @PostMapping("/media-storage/revoke-site")
    public ApiResponse<Map<String, Object>> revokeSitePublishedDisplay(
            @RequestParam Long siteId
    ) {
        int revoked = mediaStorageGateway.revokeAllPublishedDisplayForSite(null, siteId);
        return ApiResponse.ok(Map.of("siteId", String.valueOf(siteId), "revokedObjects", revoked));
    }
}
