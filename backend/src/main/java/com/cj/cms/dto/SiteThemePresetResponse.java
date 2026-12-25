package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 站点主题预设视图对象（Issue #26）。
 */
public class SiteThemePresetResponse {

    /** 主题预设主键 ID */
    private String id;

    /** 所属站点 ID */
    private String siteId;

    /** 预设名称 */
    private String name;

    /** 主题配置 JSON */
    private String themeConfigJson;

    /** 是否当前站点启用主题 */
    private boolean active;

    /** 最近更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
