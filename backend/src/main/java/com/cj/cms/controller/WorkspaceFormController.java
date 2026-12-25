package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.SaveSiteFormRequest;
import com.cj.cms.dto.SiteContactFormResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteFormService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户工作台：站点自定义联系表单草稿编辑与发布接口（Issue #16）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}/forms")
public class WorkspaceFormController {

    private final SiteFormService siteFormService;

    public WorkspaceFormController(SiteFormService siteFormService) {
        this.siteFormService = siteFormService;
    }

    /**
     * 查询站点下全部自定义联系表单（包含草稿与已发布快照）。
     */
    @GetMapping
    public ApiResponse<List<SiteContactFormResponse>> listForms(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(siteFormService.listSiteForms(siteId, principal));
    }

    /**
     * 新建站点自定义联系表单草稿。
     */
    @PostMapping
    public ApiResponse<SiteContactFormResponse> createForm(
            @PathVariable Long siteId,
            @Valid @RequestBody SaveSiteFormRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("联系表单草稿已创建", siteFormService.createForm(siteId, request, principal));
    }

    /**
     * 更新指定联系表单草稿（不影响线上已发布表单）。
     */
    @PutMapping("/{formId}")
    public ApiResponse<SiteContactFormResponse> updateForm(
            @PathVariable Long siteId,
            @PathVariable Long formId,
            @Valid @RequestBody SaveSiteFormRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("联系表单草稿已保存", siteFormService.updateFormDraft(siteId, formId, request, principal));
    }

    /**
     * 发布指定联系表单到访客端。
     */
    @PostMapping("/{formId}/publish")
    public ApiResponse<SiteContactFormResponse> publishForm(
            @PathVariable Long siteId,
            @PathVariable Long formId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("联系表单已发布上线", siteFormService.publishForm(siteId, formId, principal));
    }
}
