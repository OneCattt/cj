package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 建站模板持久化实体，对应表 {@code site_template}。
 * 建站时仅深拷贝模板快照到目标站点，后续模板修订不影响已创建站点（ADR-0005）。
 */
@TableName("site_template")
public class SiteTemplate {

    /** 主键 ID（雪花算法或预置固定 ID），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 模板唯一编码，逻辑未删除范围内唯一，非空 */
    private String code;

    /** 模板名称，非空 */
    private String name;

    /** 所属行业，非空 */
    private String industry;

    /** 模板简介，可为空 */
    private String description;

    /** 是否默认模板，0：否，1：是 */
    private Integer isDefault;

    /** 模板当前递增版本号，从 1 开始（Issue #44） */
    private Integer templateVersion;

    /** 主题预设配色与字体 JSON，非空 */
    private String themeConfigJson;

    /** 模板预设页面与区块快照 JSON，非空 */
    private String pagesSnapshotJson;

    /** 模板状态，枚举值：ACTIVE（启用）、DISABLED（停用），非空 */
    private String status;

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

    public Integer getIsDefault() {
        return isDefault;
    }

    public void setIsDefault(Integer isDefault) {
        this.isDefault = isDefault;
    }

    public Integer getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(Integer templateVersion) {
        this.templateVersion = templateVersion;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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
