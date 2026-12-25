package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客端公开文章详情响应（严格来自当前已发布快照，Issue #22）。
 */
public class PublicArticleDetailResponse {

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

    /** 客户独立站已发布品牌快照 JSON */
    private String siteBrandJson;

    /** 站点公开导航 */
    private List<PublicSitePageResponse.NavItem> navPages;

    /** 文章 ID */
    private String articleId;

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

    /** 已发布正文内容 */
    private String bodyContent;

    /** 已发布正文配图公开 URL 列表 */
    private List<String> bodyImageUrls;

    /** 当前线上版本号 */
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

    public String getArticleId() {
        return articleId;
    }

    public void setArticleId(String articleId) {
        this.articleId = articleId;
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

    public String getBodyContent() {
        return bodyContent;
    }

    public void setBodyContent(String bodyContent) {
        this.bodyContent = bodyContent;
    }

    public List<String> getBodyImageUrls() {
        return bodyImageUrls;
    }

    public void setBodyImageUrls(List<String> bodyImageUrls) {
        this.bodyImageUrls = bodyImageUrls;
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
