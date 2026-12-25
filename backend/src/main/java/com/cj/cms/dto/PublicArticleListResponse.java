package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客端公开文章列表响应（仅返回已发布快照，绝不暴露草稿文章，Issue #22）。
 */
public class PublicArticleListResponse {

    /** 站点 ID */
    private String siteId;

    /** 站点名称 */
    private String siteName;

    /** 命中的访问域名 */
    private String host;

    /** 站点默认语言 */
    private String defaultLanguage;

    /** 站点时区 */
    private String timezone;

    /** 站点主题配置 JSON */
    private String themeConfigJson;

    /** 客户独立站已发布品牌与联系方式快照 JSON */
    private String siteBrandJson;

    /** 站点公开导航 */
    private List<PublicSitePageResponse.NavItem> navPages;

    /** 当前页码 */
    private int page = 1;

    /** 每页条数 */
    private int pageSize = 12;

    /** 符合筛选条件的已发布文章总数 */
    private long total;

    /** 当前激活分类 */
    private String activeCategory;

    /** 当前激活标签 */
    private String activeTag;

    /** 站点文章分类列表（含空分类） */
    private List<ProductCategoryResponse> categories;

    /** 可用标签列表 */
    private List<String> availableTags;

    /** 已发布文章列表 */
    private List<ArticleItem> articles;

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

    public List<ArticleItem> getArticles() {
        return articles;
    }

    public void setArticles(List<ArticleItem> articles) {
        this.articles = articles;
    }

    /**
     * 公开文章列表项（严格取自己发布快照）。
     */
    public static class ArticleItem {

        /** 文章 ID */
        private String id;

        /** 路径标识 */
        private String slug;

        /** 已发布标题 */
        private String title;

        /** 已发布摘要 */
        private String summary;

        /** 已发布分类 */
        private String categoryName;

        /** 已发布标签 */
        private List<String> tags;

        /** 已发布封面图公开 URL */
        private String coverImageUrl;

        /** 当前线上发布版本号 */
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

        public String getCoverImageUrl() {
            return coverImageUrl;
        }

        public void setCoverImageUrl(String coverImageUrl) {
            this.coverImageUrl = coverImageUrl;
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
