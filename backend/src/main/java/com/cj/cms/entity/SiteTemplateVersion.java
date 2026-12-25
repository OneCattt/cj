package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 建站模板不可变版本快照实体，对应表 {@code site_template_version}（Issue #44 · Q5、Q22）。
 * 更新模板仅生成新版本，绝不修改老站；客户可按指定模板版本独立建站。
 */
@TableName("site_template_version")
public class SiteTemplateVersion {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属模板 ID */
    private Long templateId;

    /** 版本号，从 1 递增 */
    private Integer versionNo;

    /** 模板名称快照 */
    private String name;

    /** 所属行业快照 */
    private String industry;

    /** 模板简介快照 */
    private String description;

    /** 主题配置 JSON 快照 */
    private String themeConfigJson;

    /** 页面与区块结构 JSON 快照 */
    private String pagesSnapshotJson;

    /** 修改用户 ID */
    private Long updateUserId;

    /** 新增用户 ID */
    private Long createUserId;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    /** 修改时间（UTC） */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public Integer getVersionNo() { return versionNo; }
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getThemeConfigJson() { return themeConfigJson; }
    public void setThemeConfigJson(String themeConfigJson) { this.themeConfigJson = themeConfigJson; }
    public String getPagesSnapshotJson() { return pagesSnapshotJson; }
    public void setPagesSnapshotJson(String pagesSnapshotJson) { this.pagesSnapshotJson = pagesSnapshotJson; }
    public Long getUpdateUserId() { return updateUserId; }
    public void setUpdateUserId(Long updateUserId) { this.updateUserId = updateUserId; }
    public Long getCreateUserId() { return createUserId; }
    public void setCreateUserId(Long createUserId) { this.createUserId = createUserId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
}
