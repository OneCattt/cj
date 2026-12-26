package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点产品实体，对应表 {@code site_product}。
 * 保存操作仅更新草稿字段，不影响线上已发布快照（Q6、Q11、Q48）。
 */
@TableName("site_product")
public class SiteProduct {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 站点内唯一产品路径标识，非空 */
    private String slug;

    /** 产品名称（草稿态），非空 */
    private String name;

    /** 产品型号（草稿态），非空，可为空字符串 */
    private String modelNo;

    /** 产品描述（草稿态纯文本），非空 */
    private String description;

    /** 产品分类名称（草稿态），可为空串 */
    private String categoryName;

    /** 产品标签列表 JSON 数组（草稿态），可为空 */
    private String tagsJson;

    /** 产品规格列表 JSON 数组（草稿态），可为空 */
    private String specsJson;

    /** 产品草稿图片列表 JSON 数组，非空 */
    private String imagesJson;

    /** 发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布），非空 */
    private String publishStatus;

    /** 当前线上发布版本号，0 表示尚未发布 */
    private Integer publishedVersionNo;

    /** 已发布产品快照 JSON，未发布时为空 */
    private String publishedSnapshotJson;

    /** 已发布产品名称（物化查询列，草稿修改不触碰，Issue #76） */
    private String publishedName;

    /** 已发布产品型号（物化查询列） */
    private String publishedModelNo;

    /** 已发布产品分类名称（物化查询列） */
    private String publishedCategoryName;

    /** 已发布产品分类 Slug（物化查询列） */
    private String publishedCategorySlug;

    /** 已发布产品标签 JSON（物化查询列） */
    private String publishedTagsJson;

    /** 已发布产品摘要（物化查询列） */
    private String publishedSummary;

    /** 已发布封面图素材 ID（物化查询列） */
    private Long publishedCoverAssetId;

    /** 已发布图片张数（物化查询列） */
    private Integer publishedImageCount;

    /** 最近一次发布时间（UTC），未发布时为空 */
    private LocalDateTime lastPublishedTime;

    /** 创建幂等请求键，可空 */
    private String createRequestKey;

    /** 草稿乐观锁版本号，每次保存递增 */
    private Integer version;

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

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModelNo() {
        return modelNo;
    }

    public void setModelNo(String modelNo) {
        this.modelNo = modelNo;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getTagsJson() {
        return tagsJson;
    }

    public void setTagsJson(String tagsJson) {
        this.tagsJson = tagsJson;
    }

    public String getSpecsJson() {
        return specsJson;
    }

    public void setSpecsJson(String specsJson) {
        this.specsJson = specsJson;
    }

    public String getImagesJson() {
        return imagesJson;
    }

    public void setImagesJson(String imagesJson) {
        this.imagesJson = imagesJson;
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public Integer getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(Integer publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public String getPublishedSnapshotJson() {
        return publishedSnapshotJson;
    }

    public void setPublishedSnapshotJson(String publishedSnapshotJson) {
        this.publishedSnapshotJson = publishedSnapshotJson;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    public String getCreateRequestKey() {
        return createRequestKey;
    }

    public void setCreateRequestKey(String createRequestKey) {
        this.createRequestKey = createRequestKey;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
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

    public String getPublishedName() { return publishedName; }
    public void setPublishedName(String publishedName) { this.publishedName = publishedName; }
    public String getPublishedModelNo() { return publishedModelNo; }
    public void setPublishedModelNo(String publishedModelNo) { this.publishedModelNo = publishedModelNo; }
    public String getPublishedCategoryName() { return publishedCategoryName; }
    public void setPublishedCategoryName(String publishedCategoryName) { this.publishedCategoryName = publishedCategoryName; }
    public String getPublishedCategorySlug() { return publishedCategorySlug; }
    public void setPublishedCategorySlug(String publishedCategorySlug) { this.publishedCategorySlug = publishedCategorySlug; }
    public String getPublishedTagsJson() { return publishedTagsJson; }
    public void setPublishedTagsJson(String publishedTagsJson) { this.publishedTagsJson = publishedTagsJson; }
    public String getPublishedSummary() { return publishedSummary; }
    public void setPublishedSummary(String publishedSummary) { this.publishedSummary = publishedSummary; }
    public Long getPublishedCoverAssetId() { return publishedCoverAssetId; }
    public void setPublishedCoverAssetId(Long publishedCoverAssetId) { this.publishedCoverAssetId = publishedCoverAssetId; }
    public Integer getPublishedImageCount() { return publishedImageCount; }
    public void setPublishedImageCount(Integer publishedImageCount) { this.publishedImageCount = publishedImageCount; }
}
