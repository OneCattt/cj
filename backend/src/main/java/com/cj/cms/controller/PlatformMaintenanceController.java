package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.service.PublicMediaRefIndexService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台端运维与数据对账接口（存量索引分批回填与切换前差异核对，Issue #75）。
 */
@RestController
@RequestMapping("/api/platform/maintenance")
public class PlatformMaintenanceController {

    private final PublicMediaRefIndexService mediaRefIndexService;

    public PlatformMaintenanceController(PublicMediaRefIndexService mediaRefIndexService) {
        this.mediaRefIndexService = mediaRefIndexService;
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
}
