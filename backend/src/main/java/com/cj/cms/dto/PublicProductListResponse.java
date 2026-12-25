package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客公开产品列表响应，仅返回已发布产品的已发布快照，绝不暴露草稿产品（Q11、Q49）。
 */
public class PublicProductListResponse {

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

    /** 站点公开导航链接列表（仅包含已发布页面与有已发布产品时的产品列表入口） */
    private List<PublicSitePageResponse.NavItem> navPages;

    /** 当前页码（1-based） */
    private int page = 1;

    /** 每页条数 */
    private int pageSize = 12;

    /** 符合当前筛选条件的已发布产品总数（跨全部页） */
    private long total;

    /** 当前生效的分类筛选条件（名称或 slug），未筛选为空串 */
    private String activeCategory;

    /** 当前生效的标签筛选条件，未筛选为空串 */
    private String activeTag;

    /** 站点可用分类列表（包含已发布数为 0 的空分类，用于前台可识别空状态，Issue #14） */
    private List<ProductCategoryResponse> categories;

    /** 站点已发布产品可用标签集合 */
    private List<String> availableTags;

    /** 已发布产品摘要列表（严格取自已发布快照） */
    private List<ProductItem> products;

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

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public String getActiveCategory() {
        return activeCategory;
    }

    public void setActiveCategory(String activeCategory) {
        this.activeCategory = activeCategory;
    }

    public String getActiveTag() {
        return activeTag;
    }

    public void setActiveTag(String activeTag) {
        this.activeTag = activeTag;
    }

    public List<ProductCategoryResponse> getCategories() {
        return categories;
    }

    public void setCategories(List<ProductCategoryResponse> categories) {
        this.categories = categories;
    }

    public List<String> getAvailableTags() {
        return availableTags;
    }

    public void setAvailableTags(List<String> availableTags) {
        this.availableTags = availableTags;
    }

    public List<ProductItem> getProducts() {
        return products;
    }

    public void setProducts(List<ProductItem> products) {
        this.products = products;
    }

    /**
     * 公开产品列表条目（取自产品已发布快照，与详情同版本一致）。
     */
    public static class ProductItem {

        /** 产品主键 ID（字符串格式），非空 */
        private String id;

        /** 已发布产品路径标识，非空 */
        private String slug;

        /** 已发布产品名称，非空 */
        private String name;

        /** 已发布产品型号，可为空串 */
        private String modelNo;

        /** 已发布产品分类名称，可为空串 */
        private String categoryName;

        /** 已发布产品标签列表 */
        private List<String> tags;

        /** 已发布描述摘要（纯文本） */
        private String summary;

        /** 已发布主图公开读取路径，无图时为空 */
        private String coverImageUrl;

        /** 已发布图片数量 */
        private int imageCount;

        /** 当前线上发布版本号，大于等于 1 */
        private int publishedVersionNo;

        /** 最近一次发布时间（UTC） */
        private LocalDateTime lastPublishedTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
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

        public String getSummary() {
            return summary;
        }

        public void setSummary(String summary) {
            this.summary = summary;
        }

        public String getCoverImageUrl() {
            return coverImageUrl;
        }

        public void setCoverImageUrl(String coverImageUrl) {
            this.coverImageUrl = coverImageUrl;
        }

        public int getImageCount() {
            return imageCount;
        }

        public void setImageCount(int imageCount) {
            this.imageCount = imageCount;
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
    }
}
