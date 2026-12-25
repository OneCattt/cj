package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 独立站品牌与联系方式草稿及已发布快照视图对象（Issue #13 · Q52、Q59）。
 */
public class SiteBrandSettingsResponse {

    /** 站点主键 ID */
    private String siteId;

    /** 站点名称 */
    private String siteName;

    /** 访客站默认语言（默认 en） */
    private String defaultLanguage;

    /** 站点时区（默认 Asia/Shanghai） */
    private String timezone;

    /** 品牌与联系方式草稿 JSON */
    private String brandDraftJson;

    /** 品牌与联系方式已发布快照 JSON，未发布时为空 */
    private String brandPublishedJson;

    /** 最近更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public void setDefaultLanguage(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getBrandDraftJson() {
        return brandDraftJson;
    }

    public void setBrandDraftJson(String brandDraftJson) {
        this.brandDraftJson = brandDraftJson;
    }

    public String getBrandPublishedJson() {
        return brandPublishedJson;
    }

    public void setBrandPublishedJson(String brandPublishedJson) {
        this.brandPublishedJson = brandPublishedJson;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
