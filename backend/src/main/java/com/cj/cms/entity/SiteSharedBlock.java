package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点全站公共区块实体，对应表 {@code site_shared_block}（Issue #31 · Q38）。
 * 支持共享页眉（header）与共享页脚（footer），发布后所有跟随页面同步生效。
 */
@TableName("site_shared_block")
public class SiteSharedBlock {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID */
    private Long workspaceId;

    /** 所属站点 ID */
    private Long siteId;

    /** 插槽标识：header 或 footer */
    private String slotKey;

    /** 公共区块名称 */
    private String name;

    /** 草稿配置 JSON */
    private String draftConfigJson;

    /** 已发布配置快照 JSON */
    private String publishedConfigJson;

    /** 发布状态：DRAFT 或 PUBLISHED */
    private String publishStatus;

    /** 已发布版本号 */
    private Integer publishedVersionNo;

    /** 最近发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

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
    public String getSlotKey() { return slotKey; }
    public void setSlotKey(String slotKey) { this.slotKey = slotKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDraftConfigJson() { return draftConfigJson; }
    public void setDraftConfigJson(String draftConfigJson) { this.draftConfigJson = draftConfigJson; }
    public String getPublishedConfigJson() { return publishedConfigJson; }
    public void setPublishedConfigJson(String publishedConfigJson) { this.publishedConfigJson = publishedConfigJson; }
    public String getPublishStatus() { return publishStatus; }
    public void setPublishStatus(String publishStatus) { this.publishStatus = publishStatus; }
    public Integer getPublishedVersionNo() { return publishedVersionNo; }
    public void setPublishedVersionNo(Integer publishedVersionNo) { this.publishedVersionNo = publishedVersionNo; }
    public LocalDateTime getLastPublishedTime() { return lastPublishedTime; }
    public void setLastPublishedTime(LocalDateTime lastPublishedTime) { this.lastPublishedTime = lastPublishedTime; }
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
