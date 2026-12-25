package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.ContentVersionItemResponse;
import com.cj.cms.dto.SaveSiteTemplateRequest;
import com.cj.cms.dto.SiteTemplateResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.PlatformTemplateService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 平台管理后台：建站模板上架、版本修订与上下架接口（Issue #44）。
 */
@RestController
@RequestMapping("/api/platform/templates")
public class PlatformTemplateController {

    private final PlatformTemplateService templateService;

    public PlatformTemplateController(PlatformTemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping
    public ApiResponse<List<SiteTemplateResponse>> listTemplates() {
        return ApiResponse.ok(templateService.listAllTemplates());
    }

    @PostMapping
    public ApiResponse<SiteTemplateResponse> createTemplate(
            @Valid @RequestBody SaveSiteTemplateRequest request,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        return ApiResponse.ok("模板已上架", templateService.createTemplate(request, admin));
    }

    @PutMapping("/{templateId}")
    public ApiResponse<SiteTemplateResponse> updateTemplate(
            @PathVariable Long templateId,
            @Valid @RequestBody SaveSiteTemplateRequest request,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        return ApiResponse.ok("模板新版已发布（老站不受影响）", templateService.updateTemplate(templateId, request, admin));
    }

    @PatchMapping("/{templateId}/status")
    public ApiResponse<SiteTemplateResponse> updateStatus(
            @PathVariable Long templateId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        String status = body.getOrDefault("status", "ACTIVE");
        return ApiResponse.ok("模板状态已更新", templateService.updateTemplateStatus(templateId, status, admin));
    }

    @GetMapping("/{templateId}/versions")
    public ApiResponse<List<ContentVersionItemResponse>> listVersions(@PathVariable Long templateId) {
        return ApiResponse.ok(templateService.listTemplateVersions(templateId));
    }
}
