package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点文章不可变发布版本实体，对应表 {@code site_article_version}（Issue #22）。
 */
@TableName("site_article_version")
public class SiteArticleVersion {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID */
    private Long workspaceId;

    /** 所属站点 ID */
    private Long siteId;

    /** 所属文章 ID */
    private Long articleId;

    /** 递增发布版本号 */
    private Integer versionNo;

    /** 发布时路径标识快照 */
    private String slugSnapshot;

    /** 发布时标题快照 */
    private String titleSnapshot;

    /** 发布时摘要快照 */
    private String summarySnapshot;

    /** 发布时分类快照 */
    private String categoryNameSnapshot;

    /** 发布时标签 JSON 快照 */
    private String tagsSnapshotJson;

    /** 发布时封面图片素材 ID */
    private Long coverImageAssetId;

    /** 发布时正文快照 */
    private String bodySnapshot;

    /** 发布人 ID */
    private Long publisherId;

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

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getSlugSnapshot() {
        return slugSnapshot;
    }

    public void setSlugSnapshot(String slugSnapshot) {
        this.slugSnapshot = slugSnapshot;
    }

    public String getTitleSnapshot() {
        return titleSnapshot;
    }

    public void setTitleSnapshot(String titleSnapshot) {
        this.titleSnapshot = titleSnapshot;
    }

    public String getSummarySnapshot() {
        return summarySnapshot;
    }

    public void setSummarySnapshot(String summarySnapshot) {
        this.summarySnapshot = summarySnapshot;
    }

    public String getCategoryNameSnapshot() {
        return categoryNameSnapshot;
    }

    public void setCategoryNameSnapshot(String categoryNameSnapshot) {
        this.categoryNameSnapshot = categoryNameSnapshot;
    }

    public String getTagsSnapshotJson() {
        return tagsSnapshotJson;
    }

    public void setTagsSnapshotJson(String tagsSnapshotJson) {
        this.tagsSnapshotJson = tagsSnapshotJson;
    }

    public Long getCoverImageAssetId() {
        return coverImageAssetId;
    }

    public void setCoverImageAssetId(Long coverImageAssetId) {
        this.coverImageAssetId = coverImageAssetId;
    }

    public String getBodySnapshot() {
        return bodySnapshot;
    }

    public void setBodySnapshot(String bodySnapshot) {
        this.bodySnapshot = bodySnapshot;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public void setPublisherId(Long publisherId) {
        this.publisherId = publisherId;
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
