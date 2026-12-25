package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 整站发布快照摘要视图对象（Issues #28、#29）。
 */
public class SiteReleaseResponse {

    /** 快照 ID */
    private String id;

    /** 所属站点 ID */
    private String siteId;

    /** 整站发布版本号 */
    private int releaseNo;

    /** 发布或回退说明 */
    private String releaseNote;

    /** 包含的已发布页面数量 */
    private int publishedPageCount;

    /** 包含的已发布产品数量 */
    private int publishedProductCount;

    /** 包含的已发布文章数量 */
    private int publishedArticleCount;

    /** 发布时间（UTC） */
    private LocalDateTime createTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }
    public int getReleaseNo() { return releaseNo; }
    public void setReleaseNo(int releaseNo) { this.releaseNo = releaseNo; }
    public String getReleaseNote() { return releaseNote; }
    public void setReleaseNote(String releaseNote) { this.releaseNote = releaseNote; }
    public int getPublishedPageCount() { return publishedPageCount; }
    public void setPublishedPageCount(int publishedPageCount) { this.publishedPageCount = publishedPageCount; }
    public int getPublishedProductCount() { return publishedProductCount; }
    public void setPublishedProductCount(int publishedProductCount) { this.publishedProductCount = publishedProductCount; }
    public int getPublishedArticleCount() { return publishedArticleCount; }
    public void setPublishedArticleCount(int publishedArticleCount) { this.publishedArticleCount = publishedArticleCount; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
