package com.cj.cms.dto;

import java.util.List;

/**
 * 访客端公开已发布联系表单结构（仅返回已发布快照，Issue #16）。
 */
public class PublicContactFormResponse {

    /** 表单 ID */
    private String formId;

    /** 表单标识（如 contact） */
    private String formKey;

    /** 表单显示名称 */
    private String name;

    /** 当前已发布版本号 */
    private int publishedVersionNo;

    /** 已发布字段列表 */
    private List<FormFieldDefinition> fields;

    public String getFormId() {
        return formId;
    }

    public void setFormId(String formId) {
        this.formId = formId;
    }

    public String getFormKey() {
        return formKey;
    }

    public void setFormKey(String formKey) {
        this.formKey = formKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public List<FormFieldDefinition> getFields() {
        return fields;
    }

    public void setFields(List<FormFieldDefinition> fields) {
        this.fields = fields;
    }
}
