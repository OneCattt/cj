package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客公开产品详情响应，严格返回当前线上已发布快照（Q11、Q49）。
 */
public class PublicProductDetailResponse {

    /** 站点 ID（字符串格式），非空 */
    private String siteId;

    /** 站点名称，非空 */
    private String siteName;

    /** 命中的访问域名（不含端口），非空 */
    private String host;

    /** 站点默认语言代码 */
    private String defaultLanguage;

    /** 站点时区 */
    private String timezone;

    /** 站点主题配置 JSON */
    private String themeConfigJson;

    /** 客户独立站已发布品牌与联系方式快照 JSON，未发布时为空 */
    private String siteBrandJson;

    /** 站点公开导航链接列表 */
    private List<PublicSitePageResponse.NavItem> navPages;

    /** 产品主键 ID（字符串格式），非空 */
    private String productId;

    /** 已发布产品路径标识，非空 */
    private String slug;

    /** 已发布产品名称，非空 */
    private String name;

    /** 已发布产品型号，可为空串 */
    private String modelNo;

    /** 已发布产品描述（纯文本） */
    private String description;

    /** 已发布产品分类名称，可为空串 */
    private String categoryName;

    /** 已发布产品标签列表 */
    private List<String> tags;

    /** 已发布产品规格参数列表 */
    private List<ProductSpecItem> specs;

    /** 已发布产品图片列表 */
    private List<PublicProductImage> images;

    /** 当前线上发布版本号，大于等于 1 */
    private int publishedVersionNo;

    /** 最近一次发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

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

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public void setDefaultLanguage(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public String getSiteBrandJson() {
        return siteBrandJson;
    }

    public void setSiteBrandJson(String siteBrandJson) {
        this.siteBrandJson = siteBrandJson;
    }

    public List<PublicSitePageResponse.NavItem> getNavPages() {
        return navPages;
    }

    public void setNavPages(List<PublicSitePageResponse.NavItem> navPages) {
        this.navPages = navPages;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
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

    public List<PublicProductImage> getImages() {
        return images;
    }

    public void setImages(List<PublicProductImage> images) {
        this.images = images;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    /**
     * 已发布产品的公开图片条目。
     */
    public static class PublicProductImage {

        /** 媒体素材 ID（字符串格式），非空 */
        private String assetId;

        /** 原始文件名（作为 alt 默认文案） */
        private String originalName;

        /** 公开图片访问路径，如 /api/public/media/{assetId} */
        private String url;

        public PublicProductImage() {
        }

        public PublicProductImage(String assetId, String originalName, String url) {
            this.assetId = assetId;
            this.originalName = originalName;
            this.url = url;
        }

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

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }
    }
}
