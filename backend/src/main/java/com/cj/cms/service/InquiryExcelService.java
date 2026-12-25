package com.cj.cms.service;

import com.cj.cms.dto.InquiryCustomFieldSnapshot;
import com.cj.cms.dto.WorkspaceInquiryItemResponse;
import com.cj.cms.security.AuthPrincipal;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 受权限约束的询盘 Excel 全量筛选导出服务（Issue #18 · Q24、Q60）。
 * 与跨站询盘箱共用权限与筛选条件：未获隐私授权的代运营会话被拒绝（403），授权人员可导出全部页匹配记录。
 */
@Service
public class InquiryExcelService {

    private static final Logger log = LoggerFactory.getLogger(InquiryExcelService.class);

    private final SiteInquiryService siteInquiryService;
    private final SystemAuditLogService auditLogService;

    public InquiryExcelService(
            SiteInquiryService siteInquiryService,
            SystemAuditLogService auditLogService
    ) {
        this.siteInquiryService = siteInquiryService;
        this.auditLogService = auditLogService;
    }

    /**
     * 按当前筛选条件导出当前工作空间下全部匹配的询盘为 .xlsx（覆盖全量页）。
     * 内部严格校验隐私访问权限，无隐私权限的代运营人员直接抛出 403。
     */
    public byte[] exportInquiries(
            Long siteId,
            String formKey,
            String status,
            Boolean starred,
            String keyword,
            AuthPrincipal principal
    ) {
        List<WorkspaceInquiryItemResponse> rows = siteInquiryService.listAllMatchingInquiriesForExport(
                siteId, formKey, status, starred, keyword, principal
        );

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("exportedCount", rows.size());
        if (siteId != null) detail.put("siteId", String.valueOf(siteId));
        if (formKey != null && !formKey.isBlank()) detail.put("formKey", formKey.trim());
        if (status != null && !status.isBlank()) detail.put("status", status.trim());
        if (starred != null) detail.put("starred", starred);
        auditLogService.recordIfImpersonating(
                principal,
                "INQUIRY_EXPORT",
                siteId,
                "SITE_INQUIRY",
                String.valueOf(principal.workspaceId()),
                detail
        );
        log.info("询盘 Excel 导出完成: operator={}, workspaceId={}, count={}, impersonating={}",
                principal.username(), principal.workspaceId(), rows.size(), principal.isImpersonating());

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Inquiries");
            String[] headers = {
                    "InquiryID", "SiteName", "SiteHost", "FormKey", "FormName",
                    "Status", "Starred", "BuyerName", "BuyerEmail", "BuyerPhone",
                    "BuyerCompany", "Quantity", "ProductName", "ProductModelNo",
                    "Message", "CustomFields", "SourcePath", "UtmSource", "SubmittedAtUTC"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            for (int r = 0; r < rows.size(); r++) {
                WorkspaceInquiryItemResponse item = rows.get(r);
                Row row = sheet.createRow(r + 1);
                row.createCell(0).setCellValue(safe(item.getId()));
                row.createCell(1).setCellValue(safe(item.getSiteName()));
                row.createCell(2).setCellValue(safe(item.getSiteHost()));
                row.createCell(3).setCellValue(safe(item.getFormKey()));
                row.createCell(4).setCellValue(safe(item.getFormName()));
                row.createCell(5).setCellValue(safe(item.getStatus()));
                row.createCell(6).setCellValue(item.isStarred() ? "YES" : "NO");
                row.createCell(7).setCellValue(safe(item.getBuyerName()));
                row.createCell(8).setCellValue(safe(item.getBuyerEmail()));
                row.createCell(9).setCellValue(safe(item.getBuyerPhone()));
                row.createCell(10).setCellValue(safe(item.getBuyerCompany()));
                row.createCell(11).setCellValue(safe(item.getQuantity()));
                row.createCell(12).setCellValue(safe(item.getProductName()));
                row.createCell(13).setCellValue(safe(item.getProductModelNo()));
                row.createCell(14).setCellValue(safe(item.getMessage()));
                row.createCell(15).setCellValue(formatCustomFields(item.getCustomFields()));
                row.createCell(16).setCellValue(safe(item.getSourcePath()));
                row.createCell(17).setCellValue(safe(item.getUtmSource()));
                row.createCell(18).setCellValue(item.getCreateTime() == null ? "" : item.getCreateTime().toString());
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("导出询盘 Excel 失败", ex);
        }
    }

    private String formatCustomFields(List<InquiryCustomFieldSnapshot> fields) {
        if (fields == null || fields.isEmpty()) {
            return "";
        }
        return fields.stream()
                .map(f -> safe(f.getLabel()) + ": " + safe(f.getValue()))
                .collect(Collectors.joining("; "));
    }

    private String safe(String val) {
        return val == null ? "" : val;
    }
}
