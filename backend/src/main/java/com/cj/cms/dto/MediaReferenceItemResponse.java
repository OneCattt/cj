package com.cj.cms.dto;

/**
 * 媒体素材引用关系详情条目（用于删除前防护与引用展示，仅所属工作空间可见，Issues #19、#22）。
 */
public class MediaReferenceItemResponse {

    /** 引用对象类型：PRODUCT_DRAFT、PRODUCT_PUBLISHED、ARTICLE_DRAFT、ARTICLE_PUBLISHED */
    private String refType;

    /** 所属站点 ID */
    private String siteId;

    /** 所属站点名称 */
    private String siteName;

    /** 引用对象主键 ID */
    private String targetId;

    /** 引用对象标题或名称 */
    private String targetTitle;

    public MediaReferenceItemResponse() {
    }

    public MediaReferenceItemResponse(
            String refType,
            String siteId,
            String siteName,
            String targetId,
            String targetTitle
    ) {
        this.refType = refType;
        this.siteId = siteId;
        this.siteName = siteName;
        this.targetId = targetId;
        this.targetTitle = targetTitle;
    }

    public String getRefType() {
        return refType;
    }

    public void setRefType(String refType) {
        this.refType = refType;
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

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public String getTargetTitle() {
        return targetTitle;
    }

    public void setTargetTitle(String targetTitle) {
        this.targetTitle = targetTitle;
    }
}
