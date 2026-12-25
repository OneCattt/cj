package com.cj.cms.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * 访客公开站点提交询盘请求参数（Issue #6）。
 * 依赖 {@code submissionKey} 保证超时重试只入库一条，买家再次主动提交更换新键产生独立询盘。
 */
public class SubmitInquiryRequest {

    /** 客户端幂等提交键，非空，长度 1~128 */
    @NotBlank(message = "缺少提交标识，请重试")
    @Size(max = 128, message = "提交标识长度不能超过 128 个字符")
    private String submissionKey;

    /** 目标产品路径标识（产品详情页提交时必填；服务端校验已发布状态并固化快照），可选 */
    @Size(max = 128, message = "产品标识长度不能超过 128 个字符")
    private String productSlug;

    /** 关联的已发布联系表单标识（联系页提交时传入，如 contact），可选 */
    @Size(max = 64, message = "表单标识长度不能超过 64 个字符")
    private String formKey;

    /** 自定义联系表单字段提交值映射（key -> value），服务端按已发布表单定义强校验并固化快照，可选 */
    private Map<String, String> customFields;

    /** 买家姓名，非空，长度 1~120 */
    @NotBlank(message = "Please enter your name")
    @Size(max = 120, message = "Name must be at most 120 characters")
    private String buyerName;

    /** 买家联系邮箱，非空且须符合邮箱格式 */
    @NotBlank(message = "Please enter your email")
    @Email(message = "Please enter a valid email address")
    @Size(max = 160, message = "Email must be at most 160 characters")
    private String buyerEmail;

    /** 买家电话，可选 */
    @Size(max = 64, message = "Phone must be at most 64 characters")
    private String buyerPhone;

    /** 买家公司名称，可选 */
    @Size(max = 160, message = "Company must be at most 160 characters")
    private String buyerCompany;

    /** 意向采购数量，可选 */
    @Size(max = 64, message = "Quantity must be at most 64 characters")
    private String quantity;

    /** 买家询盘留言内容，非空，长度 1~5000 */
    @NotBlank(message = "Please enter your inquiry message")
    @Size(max = 5000, message = "Message must be at most 5000 characters")
    private String message;

    /** 提交时的来源页面完整 URL（含 UTM 参数），可选 */
    @Size(max = 512, message = "来源 URL 过长")
    private String sourcePageUrl;

    /** 提交时的站内相对路径，可选 */
    @Size(max = 255, message = "来源路径过长")
    private String sourcePath;

    /** 来源标记 utm_source，可选 */
    @Size(max = 128, message = "utm_source 过长")
    private String utmSource;

    /** 来源标记 utm_medium，可选 */
    @Size(max = 128, message = "utm_medium 过长")
    private String utmMedium;

    /** 来源标记 utm_campaign，可选 */
    @Size(max = 128, message = "utm_campaign 过长")
    private String utmCampaign;

    /** 浏览器 Referrer 地址，可选 */
    @Size(max = 512, message = "referrer 过长")
    private String referrerUrl;

    /** 站内访客去重标识，可选 */
    @Size(max = 64, message = "访客标识过长")
    private String visitorKey;

    public String getSubmissionKey() {
        return submissionKey;
    }

    public void setSubmissionKey(String submissionKey) {
        this.submissionKey = submissionKey;
    }

    public String getProductSlug() {
        return productSlug;
    }

    public void setProductSlug(String productSlug) {
        this.productSlug = productSlug;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public Map<String, String> getCustomFields() {
        return customFields;
    }

    public void setCustomFields(Map<String, String> customFields) {
        this.customFields = customFields;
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
}
