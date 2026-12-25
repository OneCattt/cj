package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 产品单独发布响应结果（Q11）。
 */
public class PublishProductResponse {

    /** 产品主键 ID（字符串格式），非空 */
    private String productId;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 产品路径标识，非空 */
    private String slug;

    /** 站点测试子域名，非空 */
    private String testDomain;

    /** 产品公开访问相对路径，如 /products/hydraulic-press */
    private String publicPath;

    /** 本次发布后的线上版本号，从 1 递增 */
    private int publishedVersionNo;

    /** 本次发布时间（UTC） */
    private LocalDateTime publishedTime;

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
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
