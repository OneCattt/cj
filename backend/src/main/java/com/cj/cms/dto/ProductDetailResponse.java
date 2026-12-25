package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站点产品草稿详情与私有预览视图对象，仅限所属工作空间账号读取（Q6、Q48）。
 */
public class ProductDetailResponse {

    /** 产品主键 ID（字符串格式），非空 */
    private String id;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 所属站点名称，用于私有预览展示 */
    private String siteName;

    /** 所属站点测试子域名 */
    private String testDomain;

    /** 所属站点独立主题配置 JSON，用于私有预览视觉还原 */
    private String themeConfigJson;

    /** 产品路径标识，非空 */
    private String slug;

    /** 产品名称（草稿态），非空 */
    private String name;

    /** 产品型号（草稿态），可为空字符串 */
    private String modelNo;

    /** 产品描述（草稿态纯文本），非空字符串（可为空串） */
    private String description;

    /** 产品分类名称（草稿态），可为空串 */
    private String categoryName;

    /** 产品标签列表（草稿态） */
    private List<String> tags;

    /** 产品规格参数列表（草稿态） */
    private List<ProductSpecItem> specs;

    /** 产品草稿关联的有序图片列表 */
    private List<ProductImageItem> images;

    /** 发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 当前线上发布版本号，0 表示尚未发布 */
    private int publishedVersionNo;

    /** 草稿乐观锁版本号 */
    private int version;

    /** 本次请求是否为新创建（用于幂等提示） */
    private boolean newlyCreated;

    /** 最近一次发布时间（UTC），未发布时为空 */
    private LocalDateTime lastPublishedTime;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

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

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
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

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public List<ProductSpecItem> getSpecs() {
        return specs;
    }

    public void setSpecs(List<ProductSpecItem> specs) {
        this.specs = specs;
    }

    public List<ProductImageItem> getImages() {
        return images;
    }

    public void setImages(List<ProductImageItem> images) {
        this.images = images;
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

    /**
     * 产品关联的图片条目视图对象。
     */
    public static class ProductImageItem {

        /** 媒体素材 ID（字符串格式），非空 */
        private String assetId;

        /** 原始文件名 */
        private String originalName;

        /** 文件 MIME 类型 */
        private String contentType;

        /** 原始文件大小，单位：字节 */
        private long fileSizeBytes;

        /** 私有授权读取路径 */
        private String contentPath;

        public String getAssetId() {
            return assetId;
        }

        public void setAssetId(String assetId) {
            this.assetId = assetId;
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
    }
}
