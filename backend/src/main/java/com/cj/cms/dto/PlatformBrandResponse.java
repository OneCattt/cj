package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 平台级品牌配置视图对象（Issue #13 · Q52、Q59）。
 */
public class PlatformBrandResponse {

    /** 平台显示名称，非空 */
    private String platformName;

    /** 平台 Logo 图片 URL，可为空串 */
    private String logoUrl;

    /** 平台版权声明，可为空串 */
    private String copyrightText;

    /** 平台主域名，可为空串 */
    private String platformDomain;

    /** 后台默认语言代码，默认 zh-CN */
    private String defaultAdminLocale;

    /** 最近更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getPlatformName() {
        return platformName;
    }

    public void setPlatformName(String platformName) {
        this.platformName = platformName;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getCopyrightText() {
        return copyrightText;
    }

    public void setCopyrightText(String copyrightText) {
        this.copyrightText = copyrightText;
    }

    public String getPlatformDomain() {
        return platformDomain;
    }

    public void setPlatformDomain(String platformDomain) {
        this.platformDomain = platformDomain;
    }

    public String getDefaultAdminLocale() {
        return defaultAdminLocale;
    }

    public void setDefaultAdminLocale(String defaultAdminLocale) {
        this.defaultAdminLocale = defaultAdminLocale;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
