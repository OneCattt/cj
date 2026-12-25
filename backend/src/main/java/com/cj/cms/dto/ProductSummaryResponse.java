package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站点产品列表摘要视图对象。
 */
public class ProductSummaryResponse {

    /** 产品主键 ID（字符串格式），非空 */
    private String id;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 产品路径标识，非空 */
    private String slug;

    /** 产品名称（草稿态），非空 */
    private String name;

    /** 产品型号（草稿态），可为空字符串 */
    private String modelNo;

    /** 产品分类名称（草稿态），可为空字符串 */
    private String categoryName;

    /** 产品标签列表（草稿态） */
    private List<String> tags;

    /** 产品规格项数量（草稿态） */
    private int specCount;

    /** 首张图片素材 ID（字符串格式），无图时为空 */
    private String coverImageAssetId;

    /** 首张图片私有读取路径，无图时为空 */
    private String coverImageContentPath;

    /** 已关联图片数量，单位：张 */
    private int imageCount;

    /** 发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 当前线上发布版本号，0 表示尚未发布 */
    private int publishedVersionNo;

    /** 草稿乐观锁版本号 */
    private int version;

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

    public int getSpecCount() {
        return specCount;
    }

    public void setSpecCount(int specCount) {
        this.specCount = specCount;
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

    public int getImageCount() {
        return imageCount;
    }

    public void setImageCount(int imageCount) {
        this.imageCount = imageCount;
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

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
