package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点页面持久化实体，对应表 {@code site_page}。
 * 同时存储草稿区块与已发布快照，确保未发布草稿不对访客公开（Q6）。
 */
@TableName("site_page")
public class SitePage {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 页面标识，如 home、products、about、contact，非空 */
    private String pageKey;

    /** 页面标题（草稿态），非空 */
    private String title;

    /** 已发布页面标题快照，未发布时为空 */
    private String publishedTitle;

    /** 页面访问路径，如 /、/products，同站点未删除唯一，非空 */
    private String path;

    /** 是否首页，0：否，1：是 */
    private Integer isHome;

    /** 草稿区块结构 JSON，非空 */
    private String draftBlocksJson;

    /** 已发布区块快照 JSON，未发布时为空 */
    private String publishedBlocksJson;

    /** 发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布），非空 */
    private String publishStatus;

    /** 当前线上发布版本号，0 表示尚未发布 */
    private Integer publishedVersionNo;

    /** 草稿乐观锁版本号，每次保存草稿递增，用于防止旧窗口或延迟请求覆盖新修改（#24） */
    private Integer draftVersion;

    /** 最近一次发布时间（UTC），未发布时为空 */
    private LocalDateTime lastPublishedTime;

    /** 页面展示排序，默认 0 */
    private Integer sortOrder;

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

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
        this.siteId = siteId;
    }

    public String getPageKey() {
        return pageKey;
    }

    public void setPageKey(String pageKey) {
        this.pageKey = pageKey;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPublishedTitle() {
        return publishedTitle;
    }

    public void setPublishedTitle(String publishedTitle) {
        this.publishedTitle = publishedTitle;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public Integer getIsHome() {
        return isHome;
    }

    public void setIsHome(Integer isHome) {
        this.isHome = isHome;
    }

    public String getDraftBlocksJson() {
        return draftBlocksJson;
    }

    public void setDraftBlocksJson(String draftBlocksJson) {
        this.draftBlocksJson = draftBlocksJson;
    }

    public String getPublishedBlocksJson() {
        return publishedBlocksJson;
    }

    public void setPublishedBlocksJson(String publishedBlocksJson) {
        this.publishedBlocksJson = publishedBlocksJson;
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public Integer getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(Integer publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public Integer getDraftVersion() {
        return draftVersion;
    }

    public void setDraftVersion(Integer draftVersion) {
        this.draftVersion = draftVersion;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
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
