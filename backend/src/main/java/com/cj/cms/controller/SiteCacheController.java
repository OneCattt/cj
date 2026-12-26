package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteCacheRevalidationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 工作空间站点静态缓存开关与按需刷新任务管理接口（Issue #79）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}/cache")
public class SiteCacheController {

    private final SiteCacheRevalidationService cacheRevalidationService;

    public SiteCacheController(SiteCacheRevalidationService cacheRevalidationService) {
        this.cacheRevalidationService = cacheRevalidationService;
    }

    /** #79：按站切换访客站静态缓存开关（关闭后立即退回动态渲染） */
    @PatchMapping("/settings")
    public ApiResponse<Map<String, Object>> updateCacheSettings(
            @PathVariable Long siteId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        boolean enabled = !Boolean.FALSE.equals(body.get("staticCacheEnabled"));
        return ApiResponse.ok(cacheRevalidationService.updateSiteCacheSettings(siteId, enabled, principal));
    }

    /** #79：查看当前站点最近的按需刷新任务及版本号/重试状态 */
    @GetMapping("/revalidation-tasks")
    public ApiResponse<List<Map<String, Object>>> listRevalidationTasks(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(cacheRevalidationService.listRevalidationTasks(siteId, principal));
    }

    /** #79：手动重试失败的按需刷新任务（若已有更新版本则自动跳过） */
    @PostMapping("/revalidation-tasks/{taskId}/retry")
    public ApiResponse<Map<String, Object>> retryTask(@PathVariable Long siteId, @PathVariable Long taskId) {
        var task = cacheRevalidationService.dispatchRevalidationTask(taskId);
        return ApiResponse.ok(Map.of(
                "taskId", String.valueOf(taskId),
                "status", task == null ? "NOT_FOUND" : task.getStatus(),
                "attemptCount", task == null ? 0 : task.getAttemptCount()
        ));
    }
}
