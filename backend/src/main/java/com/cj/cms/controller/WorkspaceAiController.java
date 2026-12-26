package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.AiMediaCatalogResponse;
import com.cj.cms.dto.AiTaskResponse;
import com.cj.cms.dto.ApplyAiTaskRequest;
import com.cj.cms.dto.CreateAiBlockEditRequest;
import com.cj.cms.dto.CreateAiImageGenRequest;
import com.cj.cms.dto.CreateAiPageOrVisualRequest;
import com.cj.cms.dto.CreateAiSiteBuildRequest;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceAiGatewayService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 工作空间 AI 区块精修、页面优化、整站视觉、首页生成、配图、五步建站与任务恢复接口（Issues #53–#59）。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceAiController {

    private final WorkspaceAiGatewayService aiGatewayService;

    public WorkspaceAiController(WorkspaceAiGatewayService aiGatewayService) {
        this.aiGatewayService = aiGatewayService;
    }

    /** #53：AI 只修改选中区块（返回结构化差异方案，待确认应用） */
    @PostMapping("/sites/{siteId}/pages/{pageId}/ai/block-edit")
    public ApiResponse<AiTaskResponse> createBlockEditTask(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody CreateAiBlockEditRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 区块方案已生成", aiGatewayService.createBlockEditTask(siteId, pageId, request, principal));
    }

    /** #54：AI 优化当前页面（仅作用于目标页，不动其他页面与共享头尾） */
    @PostMapping("/sites/{siteId}/pages/{pageId}/ai/page-optimize")
    public ApiResponse<AiTaskResponse> createPageOptimizeTask(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody CreateAiPageOrVisualRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 页面优化方案已生成", aiGatewayService.createPageOptimizeTask(siteId, pageId, request, principal));
    }

    /** #55：AI 刷新整站视觉（主题色与字体预览方案） */
    @PostMapping("/sites/{siteId}/ai/site-visual")
    public ApiResponse<AiTaskResponse> createSiteVisualTask(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateAiPageOrVisualRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 整站视觉方案已生成", aiGatewayService.createSiteVisualTask(siteId, request, principal));
    }

    /** #56：AI 生成完整首页（不编造缺失资质/参数，失败不覆盖原首页） */
    @PostMapping("/sites/{siteId}/ai/home-generate")
    public ApiResponse<AiTaskResponse> createHomeGenerateTask(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateAiSiteBuildRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 完整首页方案已生成", aiGatewayService.createHomeGenerateTask(siteId, request, principal));
    }

    /** #57：查询授权素材目录、客户实拍优先顺序与 AI 背景图单价 */
    @GetMapping("/ai/media-catalog")
    public ApiResponse<AiMediaCatalogResponse> getMediaCatalog(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(aiGatewayService.getMediaCatalog(principal));
    }

    /** #57：预估 AI 背景图积分（0 消耗） */
    @GetMapping("/ai/images/estimate")
    public ApiResponse<Map<String, Object>> estimateAiImages(
            @RequestParam(defaultValue = "1") int imageCount,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(aiGatewayService.estimateAiImages(imageCount, principal));
    }

    /** #57：执行或跳过 AI 背景图生成 */
    @PostMapping("/sites/{siteId}/ai/images/generate")
    public ApiResponse<AiTaskResponse> generateAiImages(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateAiImageGenRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(aiGatewayService.generateAiImages(siteId, request, principal));
    }

    /** #57：将已生成的 AI 背景图保存至工作空间共享素材库 */
    @PostMapping("/ai/tasks/{taskId}/save-image")
    public ApiResponse<MediaAssetResponse> saveGeneratedImage(
            @PathVariable Long taskId,
            @RequestParam(defaultValue = "0") int imageIndex,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("背景图已保存至共享素材库", aiGatewayService.saveGeneratedImageToLibrary(taskId, imageIndex, principal));
    }

    /** #58：五步 AI 整站建站（确认后生成多页 CJ 草稿，绝不自动发布） */
    @PostMapping("/sites/{siteId}/ai/site-wizard")
    public ApiResponse<AiTaskResponse> runFiveStepSiteWizard(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateAiSiteBuildRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("五步 AI 整站草稿已生成", aiGatewayService.runFiveStepSiteWizard(siteId, request, principal));
    }

    /** 确认应用 AI 结构化方案 */
    @PostMapping("/ai/tasks/{taskId}/apply")
    public ApiResponse<AiTaskResponse> applyTask(
            @PathVariable Long taskId,
            @RequestBody(required = false) ApplyAiTaskRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 方案已应用", aiGatewayService.applyTask(taskId, request, principal));
    }

    /** 放弃 AI 方案（有效方案放弃仍结算，未完成任务释放预占积分） */
    @PostMapping("/ai/tasks/{taskId}/discard")
    public ApiResponse<AiTaskResponse> discardTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("AI 方案已处理", aiGatewayService.discardTask(taskId, principal));
    }

    /** #59：查询 AI 任务历史与恢复状态 */
    @GetMapping("/ai/tasks")
    public ApiResponse<List<AiTaskResponse>> listTasks(
            @RequestParam(required = false) Long siteId,
            @RequestParam(required = false) String taskType,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(aiGatewayService.listTasks(siteId, taskType, principal));
    }

    /** #59：查询单个 AI 任务状态 */
    @GetMapping("/ai/tasks/{taskId}")
    public ApiResponse<AiTaskResponse> getTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(aiGatewayService.getTask(taskId, principal));
    }

    /** #59：手动触发超时任务扫描与预占积分自动释放 */
    @PostMapping("/ai/tasks/recover-timeouts")
    public ApiResponse<Map<String, Object>> recoverTimeouts(@AuthenticationPrincipal AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return ApiResponse.ok("超时任务恢复检查完成", aiGatewayService.recoverTimedOutTasks(principal.workspaceId(), principal));
    }
}
