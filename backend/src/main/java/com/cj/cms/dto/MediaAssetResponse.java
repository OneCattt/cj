package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 媒体素材视图对象（仅返回给所属工作空间，不含底层物理路径）。
 */
public class MediaAssetResponse {

    /** 媒体素材主键 ID（字符串格式），非空 */
    private String id;

    /** 上传来源站点 ID（字符串格式），可空 */
    private String siteId;

    /** 原始文件名，非空 */
    private String originalName;

    /** 文件 MIME 类型，如 image/png、image/jpeg、image/webp */
    private String contentType;

    /** 原始文件大小，单位：字节 */
    private long fileSizeBytes;

    /** 私有授权读取路径（需携带企业账号 JWT），如 /api/workspace/media/{id}/content */
    private String contentPath;

    /** 上传时间（UTC） */
    private LocalDateTime createTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getContentPath() {
        return contentPath;
    }

    public void setContentPath(String contentPath) {
        this.contentPath = contentPath;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
