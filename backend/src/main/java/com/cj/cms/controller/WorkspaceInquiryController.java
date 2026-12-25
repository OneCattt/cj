package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.WorkspaceInquiryItemResponse;
import com.cj.cms.dto.WorkspaceInquiryPageResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteInquiryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户工作台：跨站及单站询盘收件箱接口（Issue #6 · Q48）。
 * 严格按当前企业账号所属工作空间隔离数据。
 */
@RestController
@RequestMapping("/api/workspace/inquiries")
public class WorkspaceInquiryController {

    private final SiteInquiryService siteInquiryService;

    public WorkspaceInquiryController(SiteInquiryService siteInquiryService) {
        this.siteInquiryService = siteInquiryService;
    }

    /**
     * 分页查询当前工作空间下的询盘列表，支持按站点与关键词筛选。
     */
    @GetMapping
    public ApiResponse<WorkspaceInquiryPageResponse> listInquiries(
            @RequestParam(name = "siteId", required = false) Long siteId,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(siteInquiryService.listWorkspaceInquiries(siteId, keyword, page, pageSize, principal));
    }

    /**
     * 查看单条询盘详情。
     */
    @GetMapping("/{inquiryId}")
    public ApiResponse<WorkspaceInquiryItemResponse> getInquiryDetail(
            @PathVariable Long inquiryId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(siteInquiryService.getWorkspaceInquiryDetail(inquiryId, principal));
    }

    /**
     * 标记指定询盘为已读。
     */
    @PatchMapping("/{inquiryId}/read")
    public ApiResponse<WorkspaceInquiryItemResponse> markAsRead(
            @PathVariable Long inquiryId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("已标记为已读", siteInquiryService.markAsRead(inquiryId, principal));
    }
}
