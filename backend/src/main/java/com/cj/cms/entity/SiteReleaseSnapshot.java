package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 整站发布快照实体，对应表 {@code site_release_snapshot}（Issues #28、#29 · Q16、Q17）。
 * 记录每次整站发布或整站回退的完整版本集合，回退时仅恢复站点内容与主题，不影响询盘、积分与账号。
 */
@TableName("site_release_snapshot")
public class SiteReleaseSnapshot {

    /** 主键 ID */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID */
    private Long workspaceId;

    /** 所属站点 ID */
    private Long siteId;

    /** 整站递增发布版本号 */
    private Integer releaseNo;

    /** 发布或回退说明 */
    private String releaseNote;

    /** 主题配置快照 JSON */
    private String themeConfigSnapshotJson;

    /** 品牌配置快照 JSON */
    private String brandSnapshotJson;

    /** 页面已发布状态集合快照 JSON */
    private String pagesSnapshotJson;

    /** 产品已发布状态集合快照 JSON */
    private String productsSnapshotJson;

    /** 文章已发布状态集合快照 JSON */
    private String articlesSnapshotJson;

    /** 公共区块已发布快照 JSON */
    private String sharedBlocksSnapshotJson;

    /** 发布操作人 ID */
    private Long publisherId;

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
    public Integer getReleaseNo() { return releaseNo; }
    public void setReleaseNo(Integer releaseNo) { this.releaseNo = releaseNo; }
    public String getReleaseNote() { return releaseNote; }
    public void setReleaseNote(String releaseNote) { this.releaseNote = releaseNote; }
    public String getThemeConfigSnapshotJson() { return themeConfigSnapshotJson; }
    public void setThemeConfigSnapshotJson(String themeConfigSnapshotJson) { this.themeConfigSnapshotJson = themeConfigSnapshotJson; }
    public String getBrandSnapshotJson() { return brandSnapshotJson; }
    public void setBrandSnapshotJson(String brandSnapshotJson) { this.brandSnapshotJson = brandSnapshotJson; }
    public String getPagesSnapshotJson() { return pagesSnapshotJson; }
    public void setPagesSnapshotJson(String pagesSnapshotJson) { this.pagesSnapshotJson = pagesSnapshotJson; }
    public String getProductsSnapshotJson() { return productsSnapshotJson; }
    public void setProductsSnapshotJson(String productsSnapshotJson) { this.productsSnapshotJson = productsSnapshotJson; }
    public String getArticlesSnapshotJson() { return articlesSnapshotJson; }
    public void setArticlesSnapshotJson(String articlesSnapshotJson) { this.articlesSnapshotJson = articlesSnapshotJson; }
    public String getSharedBlocksSnapshotJson() { return sharedBlocksSnapshotJson; }
    public void setSharedBlocksSnapshotJson(String sharedBlocksSnapshotJson) { this.sharedBlocksSnapshotJson = sharedBlocksSnapshotJson; }
    public Long getPublisherId() { return publisherId; }
    public void setPublisherId(Long publisherId) { this.publisherId = publisherId; }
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
