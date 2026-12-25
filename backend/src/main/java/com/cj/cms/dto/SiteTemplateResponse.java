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
}
