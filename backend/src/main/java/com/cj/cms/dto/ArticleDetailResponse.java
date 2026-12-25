package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作台文章草稿详情视图对象（Issue #22）。
 */
public class ArticleDetailResponse {

    /** 文章主键 ID */
    private String id;

    /** 所属站点 ID */
    private String siteId;

    /** 所属站点名称 */
    private String siteName;

    /** 所属站点测试域名 */
    private String testDomain;

    /** 路径标识 */
    private String slug;

    /** 标题（草稿态） */
    private String title;

    /** 摘要（草稿态） */
    private String summary;

    /** 分类名称（草稿态） */
    private String categoryName;

    /** 标签列表（草稿态） */
    private List<String> tags;

    /** 封面图素材 ID，无图为空 */
    private String coverImageAssetId;

    /** 封面图私有读取路径 */
    private String coverImageContentPath;

    /** 正文内容（草稿态） */
    private String bodyContent;

    /** 正文引用素材 ID 列表 */
    private List<String> bodyMediaAssetIds;

    /** 发布状态：DRAFT、PUBLISHED */
    private String publishStatus;

    /** 已发布版本号，0 表示尚未发布 */
    private int publishedVersionNo;

    /** 草稿乐观锁版本号 */
    private int version;

    /** 本次请求是否为新创建 */
    private boolean newlyCreated;

    /** 最近一次发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

    /** 最近修改时间（UTC） */
    private LocalDateTime updateTime;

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

    public String getTestDomain() {
        return testDomain;
    }

    public void setTestDomain(String testDomain) {
        this.testDomain = testDomain;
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

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public String getCoverImageAssetId() {
        return coverImageAssetId;
    }

    public void setCoverImageAssetId(String coverImageAssetId) {
        this.coverImageAssetId = coverImageAssetId;
    }

    public String getCoverImageContentPath() {
        return coverImageContentPath;
    }

    public void setCoverImageContentPath(String coverImageContentPath) {
        this.coverImageContentPath = coverImageContentPath;
    }

    public String getBodyContent() {
        return bodyContent;
    }

    public void setBodyContent(String bodyContent) {
        this.bodyContent = bodyContent;
    }

    public List<String> getBodyMediaAssetIds() {
        return bodyMediaAssetIds;
    }

    public void setBodyMediaAssetIds(List<String> bodyMediaAssetIds) {
        this.bodyMediaAssetIds = bodyMediaAssetIds;
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
