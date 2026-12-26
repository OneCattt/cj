package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点公开媒体有效发布引用索引实体，对应表 {@code site_public_media_ref}（Issue #75）。
 * 仅记录当前已发布版本（产品/文章）的有效图片引用，草稿绝不写入，支持 O(1) 精确授权判断。
 */
@TableName("site_public_media_ref")
public class SitePublicMediaRef {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 所属站点 ID */
    private Long siteId;
    /** 被引用的媒体素材 ID */
    private Long assetId;
    /** 发布来源类型：PRODUCT、ARTICLE */
    private String sourceType;
    /** 来源业务主键 ID（产品 ID 或文章 ID） */
    private Long sourceId;
    /** 对应已发布版本号 */
    private Integer publishedVersionNo;
    /** 修改用户 ID */
    private Long updateUserId;
    /** 新增用户 ID */
    private Long createUserId;
    /** 创建时间（UTC） */
    private LocalDateTime createTime;
    /** 修改时间（UTC） */
    private LocalDateTime updateTime;
    /** 逻辑删除标记：0 未删除，1 已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getAssetId() { return assetId; }
    public void setAssetId(Long assetId) { this.assetId = assetId; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public Integer getPublishedVersionNo() { return publishedVersionNo; }
    public void setPublishedVersionNo(Integer publishedVersionNo) { this.publishedVersionNo = publishedVersionNo; }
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
