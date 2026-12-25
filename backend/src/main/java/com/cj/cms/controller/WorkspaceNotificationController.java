package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.NotificationCenterResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceNotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：站内通知中心与邮件提醒失败补发接口（Issue #7 · Q57）。
 */
@RestController
@RequestMapping("/api/workspace/notifications")
public class WorkspaceNotificationController {

    private final WorkspaceNotificationService notificationService;

    public WorkspaceNotificationController(WorkspaceNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ApiResponse<NotificationCenterResponse> getCenter(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(notificationService.getNotificationCenter(principal));
    }

    @PatchMapping("/{notificationId}/read")
    public ApiResponse<NotificationCenterResponse.NotificationItem> markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("已标记为已读", notificationService.markNotificationRead(notificationId, principal));
    }

    @PostMapping("/email-tasks/{taskId}/retry")
    public ApiResponse<NotificationCenterResponse.EmailDeliveryItem> retryEmailTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        NotificationCenterResponse.EmailDeliveryItem result = notificationService.retryEmailTask(taskId, principal);
        String msg = "SENT".equals(result.getStatus()) ? "补发邮件成功" : "补发尝试失败，可检查邮件配置后重试";
        return ApiResponse.ok(msg, result);
    }

    @PostMapping("/email-tasks/retry-failed")
    public ApiResponse<List<NotificationCenterResponse.EmailDeliveryItem>> retryAllFailed(
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("批量补发执行完成", notificationService.retryAllFailedEmailTasks(principal));
    }
}
