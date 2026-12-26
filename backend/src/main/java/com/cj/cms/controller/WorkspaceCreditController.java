package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.AdjustWorkspaceCreditsRequest;
import com.cj.cms.dto.CreditLedgerPageResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceCreditService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台端与工作空间端共享 AI 积分充值、调整、分页对账与 Excel 导出接口（Issue #51）。
 */
@RestController
public class WorkspaceCreditController {

    private final WorkspaceCreditService creditService;

    public WorkspaceCreditController(WorkspaceCreditService creditService) {
        this.creditService = creditService;
    }

    /** 平台管理员为工作空间充值或调整 AI 积分（幂等防重） */
    @PostMapping("/api/platform/workspaces/{workspaceId}/credits")
    public ApiResponse<CreditLedgerPageResponse.LedgerItem> adjustWorkspaceCredits(
            @PathVariable Long workspaceId,
            @Valid @RequestBody AdjustWorkspaceCreditsRequest request,
            @AuthenticationPrincipal AuthPrincipal admin
    ) {
        return ApiResponse.ok("积分变动已完成", creditService.adjustWorkspaceCredits(workspaceId, request, admin));
    }

    /** 平台管理员查看指定工作空间积分对账流水 */
    @GetMapping("/api/platform/workspaces/{workspaceId}/credits/ledgers")
    public ApiResponse<CreditLedgerPageResponse> platformListLedgers(
            @PathVariable Long workspaceId,
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) Long siteId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ApiResponse.ok(creditService.listLedgers(workspaceId, changeType, siteId, page, pageSize));
    }

    /** 客户工作空间分页查询共享积分余额与流水 */
    @GetMapping("/api/workspace/credits/ledgers")
    public ApiResponse<CreditLedgerPageResponse> workspaceListLedgers(
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) Long siteId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return ApiResponse.ok(creditService.listLedgers(principal.workspaceId(), changeType, siteId, page, pageSize));
    }

    /** 客户工作空间全量导出符合筛选条件的积分流水 Excel */
    @GetMapping("/api/workspace/credits/ledgers/export")
    public ResponseEntity<byte[]> workspaceExportLedgers(
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) Long siteId,
            @RequestParam(defaultValue = "Asia/Shanghai") String timezone,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        byte[] bytes = creditService.exportLedgersExcel(principal.workspaceId(), changeType, siteId, timezone);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"credit-ledgers.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }
}
