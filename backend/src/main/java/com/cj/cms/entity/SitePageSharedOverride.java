package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 单页公共区块覆盖配置实体，对应表 {@code site_page_shared_override}（Issue #31 · Q38）。
 * 模式支持 FOLLOW（跟随全站）、HIDDEN（单页隐藏，恢复后继续跟随）与 DETACHED（解除关联独立编辑）。
 */
@TableName("site_page_shared_override")
public class SitePageSharedOverride {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID */
    private Long workspaceId;

    /** 所属站点 ID */
    private Long siteId;

    /** 所属页面 ID */
    private Long pageId;

    /** 插槽标识：header 或 footer */
    private String slotKey;

    /** 覆盖模式：FOLLOW、HIDDEN、DETACHED */
    private String overrideMode;

    /** 解除关联后的单页独立配置 JSON */
    private String detachedConfigJson;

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
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getPageId() { return pageId; }
    public void setPageId(Long pageId) { this.pageId = pageId; }
    public String getSlotKey() { return slotKey; }
    public void setSlotKey(String slotKey) { this.slotKey = slotKey; }
    public String getOverrideMode() { return overrideMode; }
    public void setOverrideMode(String overrideMode) { this.overrideMode = overrideMode; }
    public String getDetachedConfigJson() { return detachedConfigJson; }
    public void setDetachedConfigJson(String detachedConfigJson) { this.detachedConfigJson = detachedConfigJson; }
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
