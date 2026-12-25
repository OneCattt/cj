package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.WorkspaceMediaService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 客户工作台：私有图片素材上传与受控读取接口（Q42、Q48、Q54）。
 * 所有接口均在 {@code /api/workspace/**} 下受 JWT 鉴权保护，匿名与跨工作空间账号均无法读取草稿图片。
 */
@RestController
@RequestMapping("/api/workspace")
public class WorkspaceMediaController {

    private final WorkspaceMediaService workspaceMediaService;

    public WorkspaceMediaController(WorkspaceMediaService workspaceMediaService) {
        this.workspaceMediaService = workspaceMediaService;
    }

    /**
     * 为指定站点上传单张产品图片至所属工作空间私有存储。
     */
    @PostMapping(value = "/sites/{siteId}/media/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MediaAssetResponse> uploadImage(
            @PathVariable Long siteId,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        MediaAssetResponse uploaded = workspaceMediaService.uploadImage(siteId, file, principal);
        return ApiResponse.ok("图片上传成功", uploaded);
    }

    /**
     * 受控读取当前工作空间的私有媒体图片字节流。
     */
    @GetMapping("/media/{assetId}/content")
    public ResponseEntity<byte[]> getMediaContent(
            @PathVariable Long assetId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        WorkspaceMediaService.LoadedMedia loaded = workspaceMediaService.loadOwnedMedia(assetId, principal);
        MediaType mediaType = MediaType.parseMediaType(loaded.asset().getContentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .body(loaded.bytes());
    }
}
