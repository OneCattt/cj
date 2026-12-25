package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客户工作台站点自定义联系表单视图对象（含草稿与已发布字段快照，Issue #16）。
 */
public class SiteContactFormResponse {

    /** 表单主键 ID */
    private String id;

    /** 所属站点 ID */
    private String siteId;

    /** 站点内唯一表单标识（如 contact） */
    private String formKey;

    /** 表单名称 */
    private String name;

    /** 草稿态字段列表 */
    private List<FormFieldDefinition> draftFields;

    /** 已发布字段快照列表（未发布为空列表） */
    private List<FormFieldDefinition> publishedFields;

    /** 发布状态：DRAFT、PUBLISHED */
    private String publishStatus;

    /** 已发布版本号，0 表示尚未发布 */
    private int publishedVersionNo;

    /** 最近一次发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

    /** 最近修改时间（UTC） */
    private LocalDateTime updateTime;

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

    public List<FormFieldDefinition> getDraftFields() {
        return draftFields;
    }

    public void setDraftFields(List<FormFieldDefinition> draftFields) {
        this.draftFields = draftFields;
    }

    public List<FormFieldDefinition> getPublishedFields() {
        return publishedFields;
    }

    public void setPublishedFields(List<FormFieldDefinition> publishedFields) {
        this.publishedFields = publishedFields;
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
