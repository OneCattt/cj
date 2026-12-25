package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 工作空间共享媒体素材视图对象（仅返回给所属工作空间，不含底层物理路径，Issues #4、#19、#20）。
 */
public class MediaAssetResponse {

    /** 媒体素材主键 ID（字符串格式），非空 */
    private String id;

    /** 上传来源站点 ID（字符串格式），可空 */
    private String siteId;

    /** 上传来源站点名称，可为空串 */
    private String siteName;

    /** 所属文件夹名称（空串为根目录） */
    private String folderName;

    /** 原始文件名，非空 */
    private String originalName;

    /** 文件 MIME 类型，如 image/png、image/jpeg、image/webp */
    private String contentType;

    /** 原始文件大小，单位：字节（计入工作空间存储额度） */
    private long fileSizeBytes;

    /** 是否存在派生压缩/裁剪图（不计入工作空间存储额度） */
    private boolean hasCompressedVariant;

    /** 派生压缩图字节数（不计入存储额度） */
    private long compressedSizeBytes;

    /** 原图宽度（像素），可空 */
    private Integer width;

    /** 原图高度（像素），可空 */
    private Integer height;

    /** 裁剪参数快照 JSON，可空 */
    private String cropJson;

    /** 当前工作空间内的引用次数（产品/文章草稿及已发布快照） */
    private int referenceCount;

    /** 本次上传是否为新创建（false 表示命中 uploadRequestKey 幂等防重） */
    private boolean newlyCreated = true;

    /** 私有授权读取原图路径（需携带企业账号 JWT），如 /api/workspace/media/{id}/content */
    private String contentPath;

    /** 私有授权读取派生压缩图路径 */
    private String compressedContentPath;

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

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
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

    public boolean isHasCompressedVariant() {
        return hasCompressedVariant;
    }

    public void setHasCompressedVariant(boolean hasCompressedVariant) {
        this.hasCompressedVariant = hasCompressedVariant;
    }

    public long getCompressedSizeBytes() {
        return compressedSizeBytes;
    }

    public void setCompressedSizeBytes(long compressedSizeBytes) {
        this.compressedSizeBytes = compressedSizeBytes;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    public String getCropJson() {
        return cropJson;
    }

    public void setCropJson(String cropJson) {
        this.cropJson = cropJson;
    }

    public int getReferenceCount() {
        return referenceCount;
    }

    public void setReferenceCount(int referenceCount) {
        this.referenceCount = referenceCount;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }

    public String getContentPath() {
        return contentPath;
    }

    public void setContentPath(String contentPath) {
        this.contentPath = contentPath;
    }

    public String getCompressedContentPath() {
        return compressedContentPath;
    }

    public void setCompressedContentPath(String compressedContentPath) {
        this.compressedContentPath = compressedContentPath;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
