package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 全站公共区块视图对象（Issue #31）。
 */
public class SiteSharedBlockResponse {

    /** 公共区块 ID */
    private String id;
    /** 站点 ID */
    private String siteId;
    /** 插槽标识：header 或 footer */
    private String slotKey;
    /** 名称 */
    private String name;
    /** 草稿配置 JSON */
    private String draftConfigJson;
    /** 已发布配置 JSON */
    private String publishedConfigJson;
    /** 发布状态：DRAFT 或 PUBLISHED */
    private String publishStatus;
    /** 已发布版本号 */
    private int publishedVersionNo;
    /** 最近发布时间 */
    private LocalDateTime lastPublishedTime;
    /** 最近更新时间 */
    private LocalDateTime updateTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }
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
    public int getPublishedVersionNo() { return publishedVersionNo; }
    public void setPublishedVersionNo(int publishedVersionNo) { this.publishedVersionNo = publishedVersionNo; }
    public LocalDateTime getLastPublishedTime() { return lastPublishedTime; }
    public void setLastPublishedTime(LocalDateTime lastPublishedTime) { this.lastPublishedTime = lastPublishedTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
