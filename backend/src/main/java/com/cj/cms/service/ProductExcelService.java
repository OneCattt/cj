package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ProductExcelImportResponse;
import com.cj.cms.dto.ProductSpecItem;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 产品 Excel 模板下载、批量导入（逐行校验、旧模板缺列不覆盖已有值）与按当前筛选导出全量页服务（Issue #15 · Q60）。
 */
@Service
public class ProductExcelService {

    private static final Logger log = LoggerFactory.getLogger(ProductExcelService.class);

    private static final String COL_SLUG = "slug";
    private static final String COL_NAME = "name";
    private static final String COL_MODEL_NO = "modelNo";
    private static final String COL_CATEGORY = "categoryName";
    private static final String COL_TAGS = "tags";
    private static final String COL_SPECS = "specs";
    private static final String COL_DESCRIPTION = "description";

    private static final List<String> TEMPLATE_HEADERS = List.of(
            COL_SLUG, COL_NAME, COL_MODEL_NO, COL_CATEGORY, COL_TAGS, COL_SPECS, COL_DESCRIPTION
    );

    private final SiteMapper siteMapper;
    private final SiteProductMapper siteProductMapper;
    private final WorkspaceProductService workspaceProductService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public ProductExcelService(
            SiteMapper siteMapper,
            SiteProductMapper siteProductMapper,
            WorkspaceProductService workspaceProductService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteProductMapper = siteProductMapper;
        this.workspaceProductService = workspaceProductService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 生成标准产品导入 Excel 模板（.xlsx）。
     * 第 1 个工作表为导入数据表头，第 2 个工作表为字段格式说明。
     */
    public byte[] generateTemplate() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet dataSheet = wb.createSheet("Products");
            Row header = dataSheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.size(); i++) {
                header.createCell(i).setCellValue(TEMPLATE_HEADERS.get(i));
            }

            Sheet guideSheet = wb.createSheet("TemplateGuide");
            String[][] notes = {
                    { "Column", "Required", "Format / Notes" },
                    { "slug", "Optional", "Matched for update when present; auto-generated for new products." },
                    { "name", "Required", "Product name (1-160 chars)." },
                    { "modelNo", "Optional", "Model number (also used to match existing product when slug is blank)." },
                    { "categoryName", "Optional", "Category name (missing column in old template preserves existing value)." },
                    { "tags", "Optional", "Comma-separated tags, e.g. CE, ISO9001, Heavy Duty" },
                    { "specs", "Optional", "Semicolon-separated Key:Value pairs, e.g. Material:316L; Pressure:PN40" },
                    { "description", "Optional", "Plain text product description." }
            };
            for (int r = 0; r < notes.length; r++) {
                Row row = guideSheet.createRow(r);
                for (int c = 0; c < notes[r].length; c++) {
                    row.createCell(c).setCellValue(notes[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("生成产品 Excel 模板失败", ex);
        }
    }

    /**
     * 批量导入站点产品 Excel：
     * 1. 按表头列名识别可用列，旧模板缺少的列绝不覆盖已有产品的原值（Q60）；
     * 2. 逐行校验与写入，失败行精确返回行号与原因，且不计入成功数；
     * 3. 导入仅写入/更新产品草稿，不自动发布到线上。
     */
    public ProductExcelImportResponse importProducts(Long siteId, MultipartFile file, AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请上传非空的 Excel（.xlsx）文件");
        }
        Long workspaceId = principal.workspaceId();
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }

        List<ProductExcelImportResponse.RowError> errors = new ArrayList<>();
        int totalRows = 0;
        int createdCount = 0;
        int updatedCount = 0;
        int failedCount = 0;
        List<String> detectedColumns = new ArrayList<>();

        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        try (InputStream is = file.getInputStream(); Workbook wb = new XSSFWorkbook(is)) {
            Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
            if (sheet == null || sheet.getRow(0) == null) {
                throw BusinessException.badRequest("Excel 缺少表头行，请使用系统下载的模板");
            }
            Row headerRow = sheet.getRow(0);
            Map<String, Integer> colIndexMap = parseHeaderMap(headerRow, formatter);
            if (colIndexMap.isEmpty()) {
                throw BusinessException.badRequest("未识别到有效的产品表头列（需包含 name / 产品名称 等字段）");
            }
            detectedColumns.addAll(colIndexMap.keySet());
            Set<String> presentColumns = colIndexMap.keySet();

            int lastRowNum = sheet.getLastRowNum();
            for (int r = 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null || isRowCompletelyBlank(row, colIndexMap.values(), formatter)) {
                    continue;
                }
                totalRows++;
                int excelRowNumber = r + 1;

                String slug = readCell(row, colIndexMap.get(COL_SLUG), formatter);
                String name = readCell(row, colIndexMap.get(COL_NAME), formatter);
                String modelNo = readCell(row, colIndexMap.get(COL_MODEL_NO), formatter);
                String categoryName = readCell(row, colIndexMap.get(COL_CATEGORY), formatter);
                String tagsRaw = readCell(row, colIndexMap.get(COL_TAGS), formatter);
                String specsRaw = readCell(row, colIndexMap.get(COL_SPECS), formatter);
                String description = readCell(row, colIndexMap.get(COL_DESCRIPTION), formatter);

                String identifier = !name.isEmpty() ? name : (!slug.isEmpty() ? slug : modelNo);

                // 字段级校验
                if (presentColumns.contains(COL_NAME) && name.isEmpty()) {
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, "产品名称（name）不能为空"));
                    continue;
                }
                if (name.length() > 160) {
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, "产品名称长度不能超过 160 个字符"));
                    continue;
                }
                if (modelNo.length() > 100) {
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, "产品型号长度不能超过 100 个字符"));
                    continue;
                }
                if (categoryName.length() > 128) {
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, "产品分类长度不能超过 128 个字符"));
                    continue;
                }

                List<ProductSpecItem> parsedSpecs = null;
                if (presentColumns.contains(COL_SPECS)) {
                    try {
                        parsedSpecs = parseSpecsCell(specsRaw);
                    } catch (IllegalArgumentException ex) {
                        failedCount++;
                        errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, ex.getMessage()));
                        continue;
                    }
                }
                List<String> parsedTags = presentColumns.contains(COL_TAGS) ? parseTagsCell(tagsRaw) : null;

                final List<ProductSpecItem> finalSpecs = parsedSpecs;
                final List<String> finalTags = parsedTags;
                try {
                    Boolean isUpdate = transactionTemplate.execute(status -> upsertRow(
                            workspaceId,
                            site.getId(),
                            principal.userId(),
                            presentColumns,
                            slug,
                            name,
                            modelNo,
                            categoryName,
                            finalTags,
                            finalSpecs,
                            description
                    ));
                    if (Boolean.TRUE.equals(isUpdate)) {
                        updatedCount++;
                    } else {
                        createdCount++;
                    }
                } catch (BusinessException | IllegalArgumentException ex) {
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, ex.getMessage()));
                } catch (Exception ex) {
                    log.warn("产品 Excel 第 {} 行导入异常: siteId={}, reason={}", excelRowNumber, siteId, ex.getMessage());
                    failedCount++;
                    errors.add(new ProductExcelImportResponse.RowError(excelRowNumber, identifier, "写入失败：" + ex.getMessage()));
                }
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw BusinessException.badRequest("无法解析上传的 Excel 文件，请确认格式为 .xlsx：" + ex.getMessage());
        }

        int successCount = createdCount + updatedCount;
        auditLogService.recordIfImpersonating(
                principal,
                "PRODUCT_EXCEL_IMPORT",
                site.getId(),
                "SITE_PRODUCT",
                String.valueOf(site.getId()),
                Map.of("totalRows", totalRows, "successCount", successCount, "failedCount", failedCount)
        );
        log.info("产品 Excel 导入完成: workspaceId={}, siteId={}, total={}, created={}, updated={}, failed={}",
                workspaceId, siteId, totalRows, createdCount, updatedCount, failedCount);

        ProductExcelImportResponse resp = new ProductExcelImportResponse();
        resp.setTotalRows(totalRows);
        resp.setSuccessCount(successCount);
        resp.setCreatedCount(createdCount);
        resp.setUpdatedCount(updatedCount);
        resp.setFailedCount(failedCount);
        resp.setDetectedColumns(detectedColumns);
        resp.setErrors(errors);
        return resp;
    }

    /**
     * 按当前筛选条件导出该站点全部匹配产品（覆盖全部页，不截断，Issue #15 · Q60）。
     */
    public byte[] exportProducts(
            Long siteId,
            String category,
            String tag,
            String publishStatus,
            String keyword,
            AuthPrincipal principal
    ) {
        List<SiteProduct> products = workspaceProductService.queryFilteredProductEntities(
                siteId, category, tag, publishStatus, keyword, principal
        );
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Products");
            List<String> headers = List.of(
                    COL_SLUG, COL_NAME, COL_MODEL_NO, COL_CATEGORY, COL_TAGS, COL_SPECS,
                    COL_DESCRIPTION, "publishStatus", "publishedVersionNo"
            );
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                headerRow.createCell(i).setCellValue(headers.get(i));
            }
            for (int r = 0; r < products.size(); r++) {
                SiteProduct p = products.get(r);
                Row row = sheet.createRow(r + 1);
                row.createCell(0).setCellValue(safeStr(p.getSlug()));
                row.createCell(1).setCellValue(safeStr(p.getName()));
                row.createCell(2).setCellValue(safeStr(p.getModelNo()));
                row.createCell(3).setCellValue(safeStr(p.getCategoryName()));
                row.createCell(4).setCellValue(formatTagsCell(workspaceProductService.readTagsJson(p.getTagsJson())));
                row.createCell(5).setCellValue(formatSpecsCell(workspaceProductService.readSpecsJson(p.getSpecsJson())));
                row.createCell(6).setCellValue(safeStr(p.getDescription()));
                row.createCell(7).setCellValue(safeStr(p.getPublishStatus()));
                row.createCell(8).setCellValue(p.getPublishedVersionNo() == null ? 0 : p.getPublishedVersionNo());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("导出产品 Excel 失败", ex);
        }
    }

    private Boolean upsertRow(
            Long workspaceId,
            Long siteId,
            Long operatorId,
            Set<String> presentColumns,
            String slug,
            String name,
            String modelNo,
            String categoryName,
            List<String> tags,
            List<ProductSpecItem> specs,
            String description
    ) {
        SiteProduct existing = findExistingForImport(workspaceId, siteId, slug, modelNo);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (existing != null) {
            // 仅覆盖本次 Excel 表头实际包含的列，旧模板缺列绝不覆盖已有值（Q60）
            if (presentColumns.contains(COL_NAME)) {
                existing.setName(name);
            }
            if (presentColumns.contains(COL_MODEL_NO)) {
                existing.setModelNo(modelNo);
            }
            if (presentColumns.contains(COL_CATEGORY)) {
                existing.setCategoryName(categoryName);
                if (!categoryName.isEmpty()) {
                    workspaceProductService.ensureCategoryExists(workspaceId, siteId, categoryName, 0, operatorId);
                }
            }
            if (presentColumns.contains(COL_TAGS) && tags != null) {
                existing.setTagsJson(workspaceProductService.writeJson(tags));
            }
            if (presentColumns.contains(COL_SPECS) && specs != null) {
                existing.setSpecsJson(workspaceProductService.writeJson(specs));
            }
            if (presentColumns.contains(COL_DESCRIPTION)) {
                existing.setDescription(description);
            }
            existing.setVersion((existing.getVersion() == null ? 0 : existing.getVersion()) + 1);
            existing.setUpdateUserId(operatorId);
            existing.setUpdateTime(now);
            siteProductMapper.updateById(existing);
            return Boolean.TRUE;
        }

        if (name.isEmpty()) {
            throw BusinessException.badRequest("新建产品必须提供产品名称（name）");
        }
        String effectiveSlug = !slug.isEmpty() ? sanitizeSlug(slug) : generateSlug(siteId, name, modelNo);
        Long slugExists = siteProductMapper.selectCount(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getSlug, effectiveSlug)
        );
        if (slugExists != null && slugExists > 0) {
            effectiveSlug = effectiveSlug + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }

        SiteProduct created = new SiteProduct();
        created.setWorkspaceId(workspaceId);
        created.setSiteId(siteId);
        created.setSlug(effectiveSlug);
        created.setName(name);
        created.setModelNo(presentColumns.contains(COL_MODEL_NO) ? modelNo : "");
        created.setDescription(presentColumns.contains(COL_DESCRIPTION) ? description : "");
        created.setCategoryName(presentColumns.contains(COL_CATEGORY) ? categoryName : "");
        created.setTagsJson(workspaceProductService.writeJson(tags == null ? List.of() : tags));
        created.setSpecsJson(workspaceProductService.writeJson(specs == null ? List.of() : specs));
        created.setImagesJson("[]");
        created.setPublishStatus("DRAFT");
        created.setPublishedVersionNo(0);
        created.setPublishedSnapshotJson(null);
        created.setLastPublishedTime(null);
        created.setVersion(0);
        created.setCreateUserId(operatorId);
        created.setUpdateUserId(operatorId);
        created.setCreateTime(now);
        created.setUpdateTime(now);
        created.setIsDeleted(0);
        siteProductMapper.insert(created);

        if (presentColumns.contains(COL_CATEGORY) && !categoryName.isEmpty()) {
            workspaceProductService.ensureCategoryExists(workspaceId, siteId, categoryName, 0, operatorId);
        }
        return Boolean.FALSE;
    }

    private SiteProduct findExistingForImport(Long workspaceId, Long siteId, String slug, String modelNo) {
        if (!slug.isEmpty()) {
            SiteProduct bySlug = siteProductMapper.selectOne(
                    new LambdaQueryWrapper<SiteProduct>()
                            .eq(SiteProduct::getWorkspaceId, workspaceId)
                            .eq(SiteProduct::getSiteId, siteId)
                            .eq(SiteProduct::getSlug, slug)
                            .last("LIMIT 1")
            );
            if (bySlug != null) {
                return bySlug;
            }
        }
        if (!modelNo.isEmpty()) {
            List<SiteProduct> byModel = siteProductMapper.selectList(
                    new LambdaQueryWrapper<SiteProduct>()
                            .eq(SiteProduct::getWorkspaceId, workspaceId)
                            .eq(SiteProduct::getSiteId, siteId)
                            .eq(SiteProduct::getModelNo, modelNo)
            );
            if (byModel.size() == 1) {
                return byModel.get(0);
            }
        }
        return null;
    }

    private Map<String, Integer> parseHeaderMap(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> map = new LinkedHashMap<>();
        short lastCell = headerRow.getLastCellNum();
        for (int c = 0; c < lastCell; c++) {
            Cell cell = headerRow.getCell(c);
            if (cell == null) continue;
            String raw = formatter.formatCellValue(cell).trim();
            String canonical = canonicalColumnName(raw);
            if (canonical != null) {
                map.putIfAbsent(canonical, c);
            }
        }
        return map;
    }

    private String canonicalColumnName(String raw) {
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "slug", "产品标识", "路径标识" -> COL_SLUG;
            case "name", "productname", "product_name", "产品名称", "名称" -> COL_NAME;
            case "modelno", "model_no", "model", "型号", "产品型号" -> COL_MODEL_NO;
            case "categoryname", "category_name", "category", "分类", "产品分类" -> COL_CATEGORY;
            case "tags", "tag", "标签", "产品标签" -> COL_TAGS;
            case "specs", "specifications", "spec", "规格", "产品规格" -> COL_SPECS;
            case "description", "desc", "描述", "产品描述" -> COL_DESCRIPTION;
            default -> null;
        };
    }

    private boolean isRowCompletelyBlank(Row row, Iterable<Integer> colIndices, DataFormatter formatter) {
        for (Integer idx : colIndices) {
            if (!readCell(row, idx, formatter).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private String readCell(Row row, Integer colIndex, DataFormatter formatter) {
        if (colIndex == null) return "";
        Cell cell = row.getCell(colIndex);
        if (cell == null) return "";
        return formatter.formatCellValue(cell).trim();
    }

    private List<String> parseTagsCell(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return workspaceProductService.normalizeTags(
                Arrays.asList(raw.split("[,，]"))
        );
    }

    private List<ProductSpecItem> parseSpecsCell(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("[")) {
            try {
                List<ProductSpecItem> list = objectMapper.readValue(trimmed, new TypeReference<>() {});
                return workspaceProductService.normalizeSpecs(list);
            } catch (Exception ex) {
                throw new IllegalArgumentException("规格 JSON 格式无效，请使用 规格名:规格值; 规格名2:规格值2");
            }
        }
        String[] parts = trimmed.split("[;；\\r\\n]+");
        List<ProductSpecItem> items = new ArrayList<>();
        for (String part : parts) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int idx = p.indexOf(':');
            if (idx < 0) idx = p.indexOf('：');
            if (idx <= 0) {
                throw new IllegalArgumentException("规格格式错误（缺少冒号分隔符）：" + p);
            }
            String k = p.substring(0, idx).trim();
            String v = p.substring(idx + 1).trim();
            if (k.isEmpty()) {
                throw new IllegalArgumentException("规格名称不能为空：" + p);
            }
            items.add(new ProductSpecItem(k, v));
        }
        return workspaceProductService.normalizeSpecs(items);
    }

    private String formatTagsCell(List<String> tags) {
        if (tags == null || tags.isEmpty()) return "";
        return String.join(", ", tags);
    }

    private String formatSpecsCell(List<ProductSpecItem> specs) {
        if (specs == null || specs.isEmpty()) return "";
        return specs.stream()
                .map(s -> safeStr(s.getName()) + ":" + safeStr(s.getValue()))
                .collect(Collectors.joining("; "));
    }

    private String sanitizeSlug(String raw) {
        String base = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9-]+", "-")
                .replaceAll("(^-+|-+$)", "");
        return base.isEmpty() ? "prod-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8) : base;
    }

    private String generateSlug(Long siteId, String name, String modelNo) {
        String source = !modelNo.isEmpty() ? (name + "-" + modelNo) : name;
        String base = source.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) base = "product";
        if (base.length() > 48) base = base.substring(0, 48).replaceAll("-+$", "");
        String candidate = base;
        Long exists = siteProductMapper.selectCount(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getSlug, candidate)
        );
        if (exists != null && exists > 0) {
            candidate = base + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        return candidate;
    }

    private String safeStr(String value) {
        return value == null ? "" : value;
    }
}
