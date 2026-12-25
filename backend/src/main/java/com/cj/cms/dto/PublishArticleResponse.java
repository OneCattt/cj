package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 单独发布文章响应对象（Issue #22）。
 */
public class PublishArticleResponse {

    /** 文章 ID */
    private String articleId;

    /** 站点 ID */
    private String siteId;

    /** 文章路径标识 */
    private String slug;

    /** 站点测试域名 */
    private String testDomain;

    /** 公开访问路径，如 /articles/{slug} */
    private String publicPath;

    /** 本次发布生成的版本号 */
    private int publishedVersionNo;

    /** 发布时间（UTC） */
    private LocalDateTime publishedTime;

    public String getArticleId() {
        return articleId;
    }

    public void setArticleId(String articleId) {
        this.articleId = articleId;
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

    public String getTestDomain() {
        return testDomain;
    }

    public void setTestDomain(String testDomain) {
        this.testDomain = testDomain;
    }

    public String getPublicPath() {
        return publicPath;
    }

    public void setPublicPath(String publicPath) {
        this.publicPath = publicPath;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public LocalDateTime getPublishedTime() {
        return publishedTime;
    }

    public void setPublishedTime(LocalDateTime publishedTime) {
        this.publishedTime = publishedTime;
    }
}
