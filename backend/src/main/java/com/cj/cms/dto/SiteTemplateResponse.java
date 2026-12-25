package com.cj.cms.dto;

/**
 * 建站模板列表项视图对象。
 */
public class SiteTemplateResponse {

    /** 模板主键 ID（字符串格式），非空 */
    private String id;

    /** 模板唯一编码，非空 */
    private String code;

    /** 模板名称，非空 */
    private String name;

    /** 所属行业，非空 */
    private String industry;

    /** 模板简介，可为空 */
    private String description;

    /** 是否为平台默认模板 */
    private boolean defaultTemplate;

    /** 模板当前递增版本号（Issue #44） */
    private int templateVersion;

    /** 模板状态：ACTIVE 或 DISABLED */
    private String status;

    /** 模板主题配置 JSON（平台管理视图返回） */
    private String themeConfigJson;

    /** 模板页面快照 JSON（平台管理视图返回） */
    private String pagesSnapshotJson;

    /** 最近更新时间（UTC） */
    private java.time.LocalDateTime updateTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isDefaultTemplate() {
        return defaultTemplate;
    }

    public void setDefaultTemplate(boolean defaultTemplate) {
        this.defaultTemplate = defaultTemplate;
    }

    public int getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(int templateVersion) {
        this.templateVersion = templateVersion;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public String getPagesSnapshotJson() {
        return pagesSnapshotJson;
    }

    public void setPagesSnapshotJson(String pagesSnapshotJson) {
        this.pagesSnapshotJson = pagesSnapshotJson;
    }

    public java.time.LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(java.time.LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
