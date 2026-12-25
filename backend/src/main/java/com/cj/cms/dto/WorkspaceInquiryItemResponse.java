package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 客户工作台询盘收件记录视图对象，用于核对原产品快照、来源标记及买家留言（Q48）。
 */
public class WorkspaceInquiryItemResponse {

    /** 询盘主键 ID（字符串格式），非空 */
    private String id;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 提交时的站点名称快照 */
    private String siteName;

    /** 提交时命中的访问域名 */
    private String siteHost;

    /** 关联产品 ID（字符串格式），可空 */
    private String productId;

    /** 提交时的产品路径标识快照 */
    private String productSlug;

    /** 提交时的产品名称快照 */
    private String productName;

    /** 提交时的产品型号快照 */
    private String productModelNo;

    /** 提交时的产品发布版本号快照 */
    private int productVersionNo;

    /** 买家姓名 */
    private String buyerName;

    /** 买家联系邮箱 */
    private String buyerEmail;

    /** 买家联系电话 */
    private String buyerPhone;

    /** 买家公司名称 */
    private String buyerCompany;

    /** 意向采购数量 */
    private String quantity;

    /** 买家完整留言内容 */
    private String message;

    /** 来源页面完整 URL（含 UTM 参数） */
    private String sourcePageUrl;

    /** 站内来源路径 */
    private String sourcePath;

    /** 来源标记 utm_source */
    private String utmSource;

    /** 来源标记 utm_medium */
    private String utmMedium;

    /** 来源标记 utm_campaign */
    private String utmCampaign;

    /** 浏览器 Referrer 来源地址 */
    private String referrerUrl;

    /** 买家请求 IP */
    private String clientIp;

    /** 买家设备 User-Agent */
    private String userAgent;

    /** 处理状态，枚举值：NEW（未读）、READ（已读）、REPLIED（已跟进） */
    private String status;

    /** 提交时间（UTC） */
    private LocalDateTime createTime;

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

    public String getSiteHost() {
        return siteHost;
    }

    public void setSiteHost(String siteHost) {
        this.siteHost = siteHost;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getProductSlug() {
        return productSlug;
    }

    public void setProductSlug(String productSlug) {
        this.productSlug = productSlug;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getProductModelNo() {
        return productModelNo;
    }

    public void setProductModelNo(String productModelNo) {
        this.productModelNo = productModelNo;
    }

    public int getProductVersionNo() {
        return productVersionNo;
    }

    public void setProductVersionNo(int productVersionNo) {
        this.productVersionNo = productVersionNo;
    }

    public String getBuyerName() {
        return buyerName;
    }

    public void setBuyerName(String buyerName) {
        this.buyerName = buyerName;
    }

    public String getBuyerEmail() {
        return buyerEmail;
    }

    public void setBuyerEmail(String buyerEmail) {
        this.buyerEmail = buyerEmail;
    }

    public String getBuyerPhone() {
        return buyerPhone;
    }

    public void setBuyerPhone(String buyerPhone) {
        this.buyerPhone = buyerPhone;
    }

    public String getBuyerCompany() {
        return buyerCompany;
    }

    public void setBuyerCompany(String buyerCompany) {
        this.buyerCompany = buyerCompany;
    }

    public String getQuantity() {
        return quantity;
    }

    public void setQuantity(String quantity) {
        this.quantity = quantity;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSourcePageUrl() {
        return sourcePageUrl;
    }

    public void setSourcePageUrl(String sourcePageUrl) {
        this.sourcePageUrl = sourcePageUrl;
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public void setSourcePath(String sourcePath) {
        this.sourcePath = sourcePath;
    }

    public String getUtmSource() {
        return utmSource;
    }

    public void setUtmSource(String utmSource) {
        this.utmSource = utmSource;
    }

    public String getUtmMedium() {
        return utmMedium;
    }

    public void setUtmMedium(String utmMedium) {
        this.utmMedium = utmMedium;
    }

    public String getUtmCampaign() {
        return utmCampaign;
    }

    public void setUtmCampaign(String utmCampaign) {
        this.utmCampaign = utmCampaign;
    }

    public String getReferrerUrl() {
        return referrerUrl;
    }

    public void setReferrerUrl(String referrerUrl) {
        this.referrerUrl = referrerUrl;
    }

    public String getClientIp() {
        return clientIp;
    }

    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
