package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点页面发布版本快照实体，对应表 {@code site_page_version}。
 * 每次手动发布生成不可变快照记录，用于线上展示与后续版本回退（Q6、Q17）。
 */
@TableName("site_page_version")
public class SitePageVersion {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 所属页面 ID，非空 */
    private Long pageId;

    /** 递增发布版本号，从 1 开始，同页面未删除唯一 */
    private Integer versionNo;

    /** 发布时的页面标题快照，非空 */
    private String titleSnapshot;

    /** 发布时的访问路径快照，非空 */
    private String pathSnapshot;

    /** 发布时的主题配置快照 JSON，非空 */
    private String themeConfigSnapshotJson;

    /** 发布时的区块内容快照 JSON，非空 */
    private String blocksSnapshotJson;

    /** 发布操作人 ID，默认 0 */
    private Long publisherId;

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

    public Long getPageId() {
        return pageId;
    }

    public void setPageId(Long pageId) {
        this.pageId = pageId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getTitleSnapshot() {
        return titleSnapshot;
    }

    public void setTitleSnapshot(String titleSnapshot) {
        this.titleSnapshot = titleSnapshot;
    }

    public String getPathSnapshot() {
        return pathSnapshot;
    }

    public void setPathSnapshot(String pathSnapshot) {
        this.pathSnapshot = pathSnapshot;
    }

    public String getThemeConfigSnapshotJson() {
        return themeConfigSnapshotJson;
    }

    public void setThemeConfigSnapshotJson(String themeConfigSnapshotJson) {
        this.themeConfigSnapshotJson = themeConfigSnapshotJson;
    }

    public String getBlocksSnapshotJson() {
        return blocksSnapshotJson;
    }

    public void setBlocksSnapshotJson(String blocksSnapshotJson) {
        this.blocksSnapshotJson = blocksSnapshotJson;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public void setPublisherId(Long publisherId) {
        this.publisherId = publisherId;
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
