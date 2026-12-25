package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 页面手动发布响应结果。
 */
public class PublishPageResponse {

    /** 页面主键 ID（字符串格式），非空 */
    private String pageId;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 页面路径，如 / */
    private String path;

    /** 站点测试子域名，非空 */
    private String testDomain;

    /** 本次发布后的版本号，从 1 递增 */
    private int publishedVersionNo;

    /** 本次发布时间（UTC） */
    private LocalDateTime publishedTime;

    public String getPageId() {
        return pageId;
    }

    public void setPageId(String pageId) {
        this.pageId = pageId;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getTestDomain() {
        return testDomain;
    }

    public void setTestDomain(String testDomain) {
        this.testDomain = testDomain;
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
