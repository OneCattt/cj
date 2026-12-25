package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.BatchMediaUploadResponse;
import com.cj.cms.dto.CropMediaRequest;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.dto.MediaReferenceItemResponse;
import com.cj.cms.dto.WorkspaceMediaLibraryResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceMediaService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 客户工作台：工作空间共享素材库、批量上传、裁剪/替换派生图、引用核对与安全删除接口（Issues #4、#19、#20、#21）。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceMediaController {

    private final WorkspaceMediaService workspaceMediaService;

    public WorkspaceMediaController(WorkspaceMediaService workspaceMediaService) {
        this.workspaceMediaService = workspaceMediaService;
    }

    /**
     * 查询当前工作空间共享素材库，支持按站点、文件夹与关键词筛选，返回共享存储用量与引用数（Issue #19）。
     */
    @GetMapping("/media")
    public ApiResponse<WorkspaceMediaLibraryResponse> listWorkspaceMedia(
            @RequestParam(name = "siteId", required = false) Long siteId,
            @RequestParam(name = "folder", required = false) String folder,
            @RequestParam(name = "keyword", required = false) String keyword,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceMediaService.listWorkspaceMedia(siteId, folder, keyword, principal));
    }

    /**
     * 上传单张图片至所属工作空间共享存储，支持文件夹与 uploadRequestKey 幂等防重（Issues #4、#19、#20、#21）。
     */
    @PostMapping(value = "/sites/{siteId}/media/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MediaAssetResponse> uploadImage(
            @PathVariable Long siteId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(name = "folder", required = false) String folder,
            @RequestParam(name = "uploadRequestKey", required = false) String uploadRequestKey,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        MediaAssetResponse uploaded = workspaceMediaService.uploadImage(siteId, file, folder, uploadRequestKey, principal);
        return ApiResponse.ok(uploaded.isNewlyCreated() ? "图片上传成功" : "图片已存在（幂等重试未重复入库）", uploaded);
    }

    /**
     * 批量上传多张图片，逐项返回成功或失败原因，单张失败不影响同批次其他文件（Issue #20）。
     */
    @PostMapping(value = "/sites/{siteId}/media/images/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<BatchMediaUploadResponse> batchUploadImages(
            @PathVariable Long siteId,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(name = "folder", required = false) String folder,
            @RequestParam(name = "uploadKeys", required = false) List<String> uploadKeys,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        BatchMediaUploadResponse res = workspaceMediaService.batchUploadImages(siteId, files, folder, uploadKeys, principal);
        return ApiResponse.ok("批量上传完成：成功 " + res.getSuccessCount() + " 张，失败 " + res.getFailedCount() + " 张", res);
    }

    /**
     * 受控读取当前工作空间的私有媒体图片字节流（支持 variant=original|compressed，默认 original 保留原图）。
     */
    @GetMapping("/media/{assetId}/content")
    public ResponseEntity<byte[]> getMediaContent(
            @PathVariable Long assetId,
            @RequestParam(name = "variant", defaultValue = "original") String variant,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        WorkspaceMediaService.LoadedMedia loaded = workspaceMediaService.loadOwnedMedia(assetId, variant, principal);
        MediaType mediaType = MediaType.parseMediaType(loaded.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Media-Variant", loaded.variant())
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .body(loaded.bytes());
    }

    /**
     * 查看指定媒体素材在当前工作空间内的全部引用关系（跨企业返回 404，Issue #19）。
     */
    @GetMapping("/media/{assetId}/references")
    public ApiResponse<List<MediaReferenceItemResponse>> listMediaReferences(
            @PathVariable Long assetId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(workspaceMediaService.listMediaReferences(assetId, principal));
    }

    /**
     * 基于保留的原图裁剪生成派生压缩展示图，不覆盖原图且不额外计入存储额度（Issue #20）。
     */
    @PostMapping("/media/{assetId}/crop")
    public ApiResponse<MediaAssetResponse> cropMedia(
            @PathVariable Long assetId,
            @Valid @RequestBody CropMediaRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("图片裁剪完成（已保留原图，不另计额度）",
                workspaceMediaService.cropMedia(assetId, request, principal));
    }

    /**
     * 替换素材的前台展示版本，同时保留原始上传文件且不重复计额（Issue #20）。
     */
    @PostMapping(value = "/media/{assetId}/replace", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MediaAssetResponse> replaceDisplayVariant(
            @PathVariable Long assetId,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("展示版本已替换（已保留原图）",
                workspaceMediaService.replaceDisplayVariant(assetId, file, principal));
    }

    /**
     * 逻辑删除未被任何产品或文章引用的素材，存在引用时返回 409 禁止误删（Issues #19、#22）。
     */
    @DeleteMapping("/media/{assetId}")
    public ApiResponse<Void> deleteMedia(
            @PathVariable Long assetId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        workspaceMediaService.deleteMedia(assetId, principal);
        return ApiResponse.ok("素材已删除并释放原图额度", null);
    }
}
