package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * AI 生成完整首页（#56）与五步 AI 整站建站（#58）请求参数。
 * 严格基于企业提供的真实资料生成，未填写认证、参数或新闻时绝不编造。
 */
public class CreateAiSiteBuildRequest {

    /** 企业名称 */
    @NotBlank(message = "企业名称不能为空")
    @Size(max = 128, message = "企业名称不能超过 128 个字符")
    private String companyName;

    /** 所属行业 */
    @NotBlank(message = "所属行业不能为空")
    @Size(max = 128, message = "所属行业不能超过 128 个字符")
    private String industry;

    /** 主营产品概述 */
    @NotBlank(message = "主营产品概述不能为空")
    @Size(max = 500, message = "主营产品概述不能超过 500 个字符")
    private String mainProducts;

    /** 企业简介与亮点（可选） */
    @Size(max = 1000, message = "企业简介不能超过 1000 个字符")
    private String companySummary;

    /** 已获得的真实资质认证（可空；为空时不编造任何认证） */
    @Size(max = 500, message = "资质认证不能超过 500 个字符")
    private String certifications;

    /** 已提供的产品规格参数说明（可空；为空时不编造任何参数） */
    @Size(max = 500, message = "规格参数不能超过 500 个字符")
    private String productSpecs;

    /** 真实联系邮箱（可选） */
    @Size(max = 128, message = "联系邮箱不能超过 128 个字符")
    private String contactEmail;

    /** 客户已上传素材 URL 列表（优先使用） */
    private List<String> customerMediaUrls;

    /** 已选授权图库素材 ID 列表（其次使用） */
    private List<String> stockAssetIds;

    /** 已确认生成的 AI 背景图 URL 列表（仅作视觉背景） */
    private List<String> aiBackgroundUrls;

    /** 风格预设：industrial-blue、minimal-slate、warm-craft、emerald-tech */
    @Size(max = 64, message = "风格标识不能超过 64 个字符")
    private String stylePreset;

    /** 是否已确认五步清单（五步建站必须为 true） */
    private Boolean confirmed = Boolean.FALSE;

    /** 首页生成时的当前草稿版本（可选，用于防并发覆盖） */
    private Integer baseDraftVersion;

    /** 工作空间内幂等键 */
    @NotBlank(message = "请求幂等键不能为空")
    @Size(max = 128, message = "幂等键不能超过 128 个字符")
    private String requestKey;

    /** 可选：模拟失败 */
    private Boolean simulateFailure = Boolean.FALSE;

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getMainProducts() { return mainProducts; }
    public void setMainProducts(String mainProducts) { this.mainProducts = mainProducts; }
    public String getCompanySummary() { return companySummary; }
    public void setCompanySummary(String companySummary) { this.companySummary = companySummary; }
    public String getCertifications() { return certifications; }
    public void setCertifications(String certifications) { this.certifications = certifications; }
    public String getProductSpecs() { return productSpecs; }
    public void setProductSpecs(String productSpecs) { this.productSpecs = productSpecs; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public List<String> getCustomerMediaUrls() { return customerMediaUrls; }
    public void setCustomerMediaUrls(List<String> customerMediaUrls) { this.customerMediaUrls = customerMediaUrls; }
    public List<String> getStockAssetIds() { return stockAssetIds; }
    public void setStockAssetIds(List<String> stockAssetIds) { this.stockAssetIds = stockAssetIds; }
    public List<String> getAiBackgroundUrls() { return aiBackgroundUrls; }
    public void setAiBackgroundUrls(List<String> aiBackgroundUrls) { this.aiBackgroundUrls = aiBackgroundUrls; }
    public String getStylePreset() { return stylePreset; }
    public void setStylePreset(String stylePreset) { this.stylePreset = stylePreset; }
    public Boolean getConfirmed() { return confirmed; }
    public void setConfirmed(Boolean confirmed) { this.confirmed = confirmed; }
    public Integer getBaseDraftVersion() { return baseDraftVersion; }
    public void setBaseDraftVersion(Integer baseDraftVersion) { this.baseDraftVersion = baseDraftVersion; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public Boolean getSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(Boolean simulateFailure) { this.simulateFailure = simulateFailure; }
}
