package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.ToggleInquiryStarRequest;
import com.cj.cms.dto.WorkspaceInquiryItemResponse;
import com.cj.cms.dto.WorkspaceInquiryPageResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.InquiryExcelService;
import com.cj.cms.service.SiteInquiryService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 客户工作台：跨站及单站询盘收件箱与受权限约束的 Excel 导出接口（Issues #6、#17、#18 · Q24、Q48、Q60）。
 * 严格按当前企业账号所属工作空间与隐私访问授权隔离数据。
 */
@RestController
@RequestMapping("/api/workspace/inquiries")
public class WorkspaceInquiryController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final SiteInquiryService siteInquiryService;
    private final InquiryExcelService inquiryExcelService;

    public WorkspaceInquiryController(
            SiteInquiryService siteInquiryService,
            InquiryExcelService inquiryExcelService
    ) {
        this.siteInquiryService = siteInquiryService;
        this.inquiryExcelService = inquiryExcelService;
    }

    /**
     * 分页查询当前工作空间下的跨站询盘列表，支持按站点、表单、状态、星标与关键词筛选，返回跨分页完整未读数。
     */
    @GetMapping
    public ApiResponse<WorkspaceInquiryPageResponse> listInquiries(
            @RequestParam(name = "siteId", required = false) Long siteId,
            @RequestParam(name = "formKey", required = false) String formKey,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "starred", required = false) Boolean starred,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(siteInquiryService.listWorkspaceInquiries(
                siteId, formKey, status, starred, keyword, page, pageSize, principal
        ));
    }

    /**
     * 按当前筛选条件导出全部匹配询盘为 Excel（覆盖全量页）；无隐私授权的代运营会话返回 403（Issue #18）。
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportInquiries(
            @RequestParam(name = "siteId", required = false) Long siteId,
            @RequestParam(name = "formKey", required = false) String formKey,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "starred", required = false) Boolean starred,
            @RequestParam(name = "keyword", required = false) String keyword,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        byte[] bytes = inquiryExcelService.exportInquiries(siteId, formKey, status, starred, keyword, principal);
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("inquiries-export.xlsx", StandardCharsets.UTF_8).build().toString())
                .body(bytes);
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

    /**
     * 切换指定询盘的星标状态（Issue #17）。
     */
    @PatchMapping("/{inquiryId}/star")
    public ApiResponse<WorkspaceInquiryItemResponse> toggleStar(
            @PathVariable Long inquiryId,
            @RequestBody ToggleInquiryStarRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        boolean starred = request != null && request.isStarred();
        return ApiResponse.ok(
                starred ? "已加星标" : "已取消星标",
                siteInquiryService.toggleStar(inquiryId, starred, principal)
        );
    }
}
