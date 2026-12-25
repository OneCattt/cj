package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 买家询盘收件持久化实体，对应表 {@code site_inquiry}。
 * 保留提交时的原产品快照与来源信息，后续产品编辑或版本回退不改变历史询盘记录（Q17、Q48）。
 */
@TableName("site_inquiry")
public class SiteInquiry {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 提交时的站点名称快照，非空 */
    private String siteNameSnapshot;

    /** 提交时命中的访问域名，非空 */
    private String siteHost;

    /** 客户端提交幂等键，同站点未删除唯一，用于网络超时重试防重 */
    private String submissionKey;

    /** 关联产品 ID，非产品页提交时可空 */
    private Long productId;

    /** 提交时的产品路径标识快照，可为空串 */
    private String productSlug;

    /** 提交时的产品名称快照，可为空串 */
    private String productNameSnapshot;

    /** 提交时的产品型号快照，可为空串 */
    private String productModelSnapshot;

    /** 提交时的产品发布版本号快照，非产品页提交为 0 */
    private Integer productVersionSnapshot;

    /** 买家姓名，非空 */
    private String buyerName;

    /** 买家联系邮箱，非空 */
    private String buyerEmail;

    /** 买家联系电话，可选 */
    private String buyerPhone;

    /** 买家公司名称，可选 */
    private String buyerCompany;

    /** 意向采购数量，可选 */
    private String quantity;

    /** 买家留言内容，非空 */
    private String message;

    /** 来源页面完整 URL（含 UTM 查询参数），可选 */
    private String sourcePageUrl;

    /** 提交时的站内相对路径，如 /products/valve-b */
    private String sourcePath;

    /** 来源标记 utm_source，可选 */
    private String utmSource;

    /** 来源标记 utm_medium，可选 */
    private String utmMedium;

    /** 来源标记 utm_campaign，可选 */
    private String utmCampaign;

    /** 浏览器 Referrer 来源地址，可选 */
    private String referrerUrl;

    /** 站内访客去重标识，可选 */
    private String visitorKey;

    /** 买家请求 IP，可选 */
    private String clientIp;

    /** 买家设备 User-Agent，可选 */
    private String userAgent;

    /** 处理状态，枚举值：NEW（未读）、READ（已读）、REPLIED（已跟进） */
    private String status;

    /** 关联自定义联系表单 ID，默认产品询盘可空 */
    private Long formId;

    /** 表单标识快照（如 product_inquiry、contact） */
    private String formKey;

    /** 提交时表单名称快照 */
    private String formNameSnapshot;

    /** 提交时表单发布版本号快照 */
    private Integer formVersionSnapshot;

    /** 提交时固化的自定义字段值快照 JSON */
    private String customFieldsSnapshotJson;

    /** 星标标记，0：未星标，1：已星标 */
    private Integer starred;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC），毫秒精度 */
    private LocalDateTime createTime;

    /** 修改时间（UTC），毫秒精度 */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getSiteNameSnapshot() {
        return siteNameSnapshot;
    }

    public void setSiteNameSnapshot(String siteNameSnapshot) {
        this.siteNameSnapshot = siteNameSnapshot;
    }

    public String getSiteHost() {
        return siteHost;
    }

    public void setSiteHost(String siteHost) {
        this.siteHost = siteHost;
    }

    public String getSubmissionKey() {
        return submissionKey;
    }

    public void setSubmissionKey(String submissionKey) {
        this.submissionKey = submissionKey;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public String getProductSlug() {
        return productSlug;
    }

    public void setProductSlug(String productSlug) {
        this.productSlug = productSlug;
    }

    public String getProductNameSnapshot() {
        return productNameSnapshot;
    }

    public void setProductNameSnapshot(String productNameSnapshot) {
        this.productNameSnapshot = productNameSnapshot;
    }

    public String getProductModelSnapshot() {
        return productModelSnapshot;
    }

    public void setProductModelSnapshot(String productModelSnapshot) {
        this.productModelSnapshot = productModelSnapshot;
    }

    public Integer getProductVersionSnapshot() {
        return productVersionSnapshot;
    }

    public void setProductVersionSnapshot(Integer productVersionSnapshot) {
        this.productVersionSnapshot = productVersionSnapshot;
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

    public String getVisitorKey() {
        return visitorKey;
    }

    public void setVisitorKey(String visitorKey) {
        this.visitorKey = visitorKey;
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

    public Long getFormId() {
        return formId;
    }

    public void setFormId(Long formId) {
        this.formId = formId;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public String getFormNameSnapshot() {
        return formNameSnapshot;
    }

    public void setFormNameSnapshot(String formNameSnapshot) {
        this.formNameSnapshot = formNameSnapshot;
    }

    public Integer getFormVersionSnapshot() {
        return formVersionSnapshot;
    }

    public void setFormVersionSnapshot(Integer formVersionSnapshot) {
        this.formVersionSnapshot = formVersionSnapshot;
    }

    public String getCustomFieldsSnapshotJson() {
        return customFieldsSnapshotJson;
    }

    public void setCustomFieldsSnapshotJson(String customFieldsSnapshotJson) {
        this.customFieldsSnapshotJson = customFieldsSnapshotJson;
    }

    public Integer getStarred() {
        return starred;
    }

    public void setStarred(Integer starred) {
        this.starred = starred;
    }

    public Long getUpdateUserId() {
        return updateUserId;
    }

    public void setUpdateUserId(Long updateUserId) {
        this.updateUserId = updateUserId;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
