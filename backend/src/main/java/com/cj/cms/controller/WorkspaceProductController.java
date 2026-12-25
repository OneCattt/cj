package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.CreateProductCategoryRequest;
import com.cj.cms.dto.ProductCategoryResponse;
import com.cj.cms.dto.ProductDetailResponse;
import com.cj.cms.dto.ProductExcelImportResponse;
import com.cj.cms.dto.ProductSummaryResponse;
import com.cj.cms.dto.PublishProductResponse;
import com.cj.cms.dto.SaveProductDraftRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.ProductExcelService;
import com.cj.cms.service.ProductPublishService;
import com.cj.cms.service.WorkspaceProductService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 客户工作台：站点产品分类/草稿录入、私有预览、单独发布与 Excel 导入导出接口（Issues #4、#5、#14、#15）。
 * 匿名请求返回 401，跨企业或跨站点请求返回 404，草稿绝不对外公开。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceProductController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final WorkspaceProductService workspaceProductService;
    private final ProductPublishService productPublishService;
    private final ProductExcelService productExcelService;

    public WorkspaceProductController(
            WorkspaceProductService workspaceProductService,
            ProductPublishService productPublishService,
            ProductExcelService productExcelService
    ) {
        this.workspaceProductService = workspaceProductService;
        this.productPublishService = productPublishService;
        this.productExcelService = productExcelService;
    }

    /**
     * 获取指定站点下的产品分类列表（含空分类，Issue #14）。
     */
    @GetMapping("/categories")
    public ApiResponse<List<ProductCategoryResponse>> listCategories(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceProductService.listCategories(siteId, principal));
    }

    /**
     * 新建站点产品分类（Issue #14）。
     */
    @PostMapping("/categories")
    public ApiResponse<ProductCategoryResponse> createCategory(
            @PathVariable Long siteId,
            @Valid @RequestBody CreateProductCategoryRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("分类已保存", workspaceProductService.createCategory(siteId, request, principal));
    }

    /**
     * 逻辑删除站点产品分类（Issue #14）。
     */
    @DeleteMapping("/categories/{categoryId}")
    public ApiResponse<Void> deleteCategory(
            @PathVariable Long siteId,
            @PathVariable Long categoryId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        workspaceProductService.deleteCategory(siteId, categoryId, principal);
        return ApiResponse.ok("分类已删除", null);
    }

    /**
     * 获取指定站点下的产品草稿列表（支持按分类、标签、发布状态与关键词筛选，Issues #14、#15）。
     */
    @GetMapping("/products")
    public ApiResponse<List<ProductSummaryResponse>> listProducts(
            @PathVariable Long siteId,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "publishStatus", required = false) String publishStatus,
            @RequestParam(name = "keyword", required = false) String keyword,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceProductService.listProducts(
                siteId, category, tag, publishStatus, keyword, principal
        ));
    }

    /**
     * 下载产品批量导入 Excel 模板（.xlsx，Issue #15）。
     */
    @GetMapping("/products/excel/template")
    public ResponseEntity<byte[]> downloadExcelTemplate(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        // 校验站点归属权限
        workspaceProductService.listCategories(siteId, principal);
        byte[] bytes = productExcelService.generateTemplate();
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("products-template.xlsx", StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }

    /**
     * 导入产品 Excel（逐行校验、行号定位错误、旧模板缺列不覆盖已有值，Issue #15 · Q60）。
     */
    @PostMapping(value = "/products/excel/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ProductExcelImportResponse> importExcel(
            @PathVariable Long siteId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        ProductExcelImportResponse res = productExcelService.importProducts(siteId, file, principal);
        String msg = res.getFailedCount() == 0
                ? "导入完成：成功 " + res.getSuccessCount() + " 行"
                : "导入完成：成功 " + res.getSuccessCount() + " 行，失败 " + res.getFailedCount() + " 行";
        return ApiResponse.ok(msg, res);
    }

    /**
     * 按当前筛选条件导出该站点全部匹配产品为 Excel（覆盖全量页，Issue #15 · Q60）。
     */
    @GetMapping("/products/excel/export")
    public ResponseEntity<byte[]> exportExcel(
            @PathVariable Long siteId,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "tag", required = false) String tag,
            @RequestParam(name = "publishStatus", required = false) String publishStatus,
            @RequestParam(name = "keyword", required = false) String keyword,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        byte[] bytes = productExcelService.exportProducts(siteId, category, tag, publishStatus, keyword, principal);
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("products-export.xlsx", StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }

    /**
     * 新建产品草稿。
     */
    @PostMapping("/products")
    public ApiResponse<ProductDetailResponse> createProduct(
            @PathVariable Long siteId,
            @Valid @RequestBody SaveProductDraftRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        ProductDetailResponse created = workspaceProductService.createProductDraft(siteId, request, principal);
        String msg = created.isNewlyCreated() ? "产品草稿已保存" : "该产品创建请求已处理";
        return ApiResponse.ok(msg, created);
    }

    /**
     * 读取指定产品草稿详情（供重开编辑与私有预览使用）。
     */
    @GetMapping("/products/{productId}")
    public ApiResponse<ProductDetailResponse> getProductDetail(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceProductService.getProductDetail(siteId, productId, principal));
    }

    /**
     * 私有预览接口（与详情同源校验，明确区分私有预览语义，匿名 401、越权 404）。
     */
    @GetMapping("/products/{productId}/preview")
    public ApiResponse<ProductDetailResponse> previewProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceProductService.getProductDetail(siteId, productId, principal));
    }

    /**
     * 更新指定产品草稿，仅更新草稿字段，不影响线上已发布版本。
     */
    @PutMapping("/products/{productId}")
    public ApiResponse<ProductDetailResponse> updateProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @Valid @RequestBody SaveProductDraftRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        ProductDetailResponse updated = workspaceProductService.updateProductDraft(siteId, productId, request, principal);
        return ApiResponse.ok("产品草稿已保存", updated);
    }

    /**
     * 单独发布指定产品，不影响其他产品草稿及页面草稿（Q11）。
     */
    @PostMapping("/products/{productId}/publish")
    public ApiResponse<PublishProductResponse> publishProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        PublishProductResponse published = productPublishService.publishProduct(siteId, productId, principal);
        return ApiResponse.ok("产品发布成功", published);
    }

    /**
     * 逻辑删除未发布的产品草稿。
     */
    @DeleteMapping("/products/{productId}")
    public ApiResponse<Void> deleteProduct(
            @PathVariable Long siteId,
            @PathVariable Long productId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        workspaceProductService.deleteProductDraft(siteId, productId, principal);
        return ApiResponse.ok("产品草稿已删除", null);
    }
}
