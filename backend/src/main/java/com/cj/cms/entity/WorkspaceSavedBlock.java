package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 工作空间“我的区块”共享设计库实体，对应表 {@code workspace_saved_block}（Issue #32 · Q40）。
 * 仅本工作空间可见；插入页面生成独立副本，删除库中设计不改变已有页面。
 */
@TableName("workspace_saved_block")
public class WorkspaceSavedBlock {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID */
    private Long workspaceId;

    /** 来源站点 ID（可空；跨站插入时触发业务数据重新绑定提示） */
    private Long sourceSiteId;

    /** 设计名称 */
    private String name;

    /** 分类名称 */
    private String category;

    /** 区块类型 */
    private String blockType;

    /** 区块结构模板 JSON */
    private String blockJson;

    /** 预览摘要文案 */
    private String previewSummary;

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
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSourceSiteId() { return sourceSiteId; }
    public void setSourceSiteId(Long sourceSiteId) { this.sourceSiteId = sourceSiteId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getBlockType() { return blockType; }
    public void setBlockType(String blockType) { this.blockType = blockType; }
    public String getBlockJson() { return blockJson; }
    public void setBlockJson(String blockJson) { this.blockJson = blockJson; }
    public String getPreviewSummary() { return previewSummary; }
    public void setPreviewSummary(String previewSummary) { this.previewSummary = previewSummary; }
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
