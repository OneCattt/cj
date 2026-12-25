package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 工作空间媒体素材实体，对应表 {@code media_asset}。
 * 默认归属工作空间且私有（{@code isPublic = 0}），防止未授权访客读取草稿预览图片（Q42、Q48、Q54）。
 */
@TableName("media_asset")
public class MediaAsset {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 上传来源站点 ID，可空 */
    private Long siteId;

    /** 文件夹名称（空串表示根目录），非空 */
    private String folderName;

    /** 上传幂等请求键（重试防重），可空 */
    private String uploadRequestKey;

    /** 原始文件名，非空 */
    private String originalName;

    /** 文件 MIME 类型，如 image/png、image/jpeg、image/webp，非空 */
    private String contentType;

    /** 原始文件大小，单位：字节，非空（计入工作空间存储额度） */
    private Long fileSizeBytes;

    /** 底层原图存储相对路径键，非空 */
    private String storageKey;

    /** 派生压缩/裁剪图存储相对路径键（不计入工作空间存储额度），可空 */
    private String compressedStorageKey;

    /** 派生压缩图 MIME 类型，可空 */
    private String compressedContentType;

    /** 派生压缩图大小（字节，不计入工作空间额度） */
    private Long compressedSizeBytes;

    /** 原图宽度（像素），可空 */
    private Integer width;

    /** 原图高度（像素），可空 */
    private Integer height;

    /** 裁剪参数快照 JSON（始终保留原图），可空 */
    private String cropJson;

    /** 文件 SHA-256 摘要，可空 */
    private String sha256;

    /** 公开标记，0：仅工作空间私有，1：允许公开访问 */
    private Integer isPublic;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC），毫秒精度 */
    private LocalDateTime createTime;

    /** 修改时间（UTC），毫秒精度 */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
    }

    public String getUploadRequestKey() {
        return uploadRequestKey;
    }

    public void setUploadRequestKey(String uploadRequestKey) {
        this.uploadRequestKey = uploadRequestKey;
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

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getCompressedStorageKey() {
        return compressedStorageKey;
    }

    public void setCompressedStorageKey(String compressedStorageKey) {
        this.compressedStorageKey = compressedStorageKey;
    }

    public String getCompressedContentType() {
        return compressedContentType;
    }

    public void setCompressedContentType(String compressedContentType) {
        this.compressedContentType = compressedContentType;
    }

    public Long getCompressedSizeBytes() {
        return compressedSizeBytes;
    }

    public void setCompressedSizeBytes(Long compressedSizeBytes) {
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

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public Integer getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Integer isPublic) {
        this.isPublic = isPublic;
    }

    public Long getUpdateUserId() {
        return updateUserId;
    }

    public void setUpdateUserId(Long updateUserId) {
        this.updateUserId = updateUserId;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
