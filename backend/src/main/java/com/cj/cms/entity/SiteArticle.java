package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点文章持久化实体，对应表 {@code site_article}（Issue #22 · Q11、Q42）。
 * 草稿编辑与已发布快照严格隔离；独立发布文章不影响首页或其他页面草稿。
 */
@TableName("site_article")
public class SiteArticle {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 站点内唯一文章路径标识，非空 */
    private String slug;

    /** 文章标题（草稿态），非空 */
    private String title;

    /** 文章摘要（草稿态），可为空串 */
    private String summary;

    /** 文章分类名称（草稿态），可为空串 */
    private String categoryName;

    /** 文章标签列表 JSON 数组（草稿态） */
    private String tagsJson;

    /** 封面图片素材 ID（草稿态），可空 */
    private Long coverImageAssetId;

    /** 文章正文内容（草稿态），非空 */
    private String bodyContent;

    /** 正文引用的图片素材 ID 列表 JSON（草稿态），用于引用保护 */
    private String bodyMediaAssetIdsJson;

    /** 发布状态：DRAFT、PUBLISHED */
    private String publishStatus;

    /** 当前线上发布版本号，0 表示尚未发布 */
    private Integer publishedVersionNo;

    /** 已发布文章快照 JSON，未发布为空 */
    private String publishedSnapshotJson;

    /** 最近一次发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

    /** 创建幂等请求键，可空 */
    private String createRequestKey;

    /** 草稿乐观锁版本号 */
    private Integer version;

    /** 修改用户 ID */
    private Long updateUserId;

    /** 新增用户 ID */
    private Long createUserId;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    /** 修改时间（UTC） */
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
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

    public Long getCoverImageAssetId() {
        return coverImageAssetId;
    }

    public void setCoverImageAssetId(Long coverImageAssetId) {
        this.coverImageAssetId = coverImageAssetId;
    }

    public String getBodyContent() {
        return bodyContent;
    }

    public void setBodyContent(String bodyContent) {
        this.bodyContent = bodyContent;
    }

    public String getBodyMediaAssetIdsJson() {
        return bodyMediaAssetIdsJson;
    }

    public void setBodyMediaAssetIdsJson(String bodyMediaAssetIdsJson) {
        this.bodyMediaAssetIdsJson = bodyMediaAssetIdsJson;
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
}
