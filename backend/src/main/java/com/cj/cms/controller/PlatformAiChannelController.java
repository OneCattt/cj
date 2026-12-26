package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.AiModelCallLogResponse;
import com.cj.cms.dto.AiModelChannelResponse;
import com.cj.cms.dto.SaveAiModelChannelRequest;
import com.cj.cms.dto.TestAiChannelRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.PlatformAiChannelService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台端 AI 模型渠道配置、试调用与调用成本日志接口（Issue #52）。
 */
@RestController
@RequestMapping("/api/platform/ai")
public class PlatformAiChannelController {

    private final PlatformAiChannelService channelService;

    public PlatformAiChannelController(PlatformAiChannelService channelService) {
        this.channelService = channelService;
    }

    /** 查询全部场景的模型渠道配置（仅返回脱敏密钥） */
    @GetMapping("/channels")
    public ApiResponse<List<AiModelChannelResponse>> listChannels() {
        return ApiResponse.ok(channelService.listChannels());
    }

    /** 保存指定场景的模型渠道配置 */
    @PutMapping("/channels/{sceneCode}")
    public ApiResponse<AiModelChannelResponse> saveChannel(
            @PathVariable String sceneCode,
            @Valid @RequestBody SaveAiModelChannelRequest request,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        return ApiResponse.ok("模型渠道已保存", channelService.saveChannel(sceneCode, request, admin));
    }

    /** 试调用指定场景模型渠道并持久化脱敏调用日志 */
    @PostMapping("/channels/{sceneCode}/test")
    public ApiResponse<AiModelCallLogResponse.CallLogItem> testChannel(
            @PathVariable String sceneCode,
            @RequestBody(required = false) TestAiChannelRequest request,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        return ApiResponse.ok("试调用已执行", channelService.testChannel(sceneCode, request, admin));
    }

    /** 查询模型调用记录与成本汇总（平台实际 USD 成本与客户积分分列） */
    @GetMapping("/call-logs")
    public ApiResponse<AiModelCallLogResponse> listCallLogs(
            @RequestParam(required = false) String sceneCode,
            @RequestParam(required = false) Long workspaceId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ApiResponse.ok(channelService.listCallLogs(sceneCode, workspaceId, status, limit));
    }
}
