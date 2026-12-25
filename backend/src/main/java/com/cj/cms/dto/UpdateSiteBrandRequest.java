package com.cj.cms.dto;

import jakarta.validation.constraints.Size;

/**
 * 外贸企业更新独立站品牌与联系方式草稿请求参数（Issue #13 · Q44、Q52、Q59）。
 * 保存仅更新站点草稿，发布后才对访客生效，且与平台品牌完全独立。
 */
public class UpdateSiteBrandRequest {

    /** 独立站品牌名称，可选（为空时前台展示站点名称） */
    @Size(max = 128, message = "品牌名称长度不能超过 128 个字符")
    private String brandName;

    /** 独立站 Logo 地址（仅允许 http/https 或相对路径），可选 */
    @Size(max = 512, message = "Logo 地址长度不能超过 512 个字符")
    private String logoUrl;

    /** 独立站页脚版权文案，可选 */
    @Size(max = 255, message = "版权文案长度不能超过 255 个字符")
    private String copyrightText;

    /** 对外联系邮箱，可选 */
    @Size(max = 160, message = "联系邮箱长度不能超过 160 个字符")
    private String contactEmail;

    /** 对外联系电话，可选 */
    @Size(max = 64, message = "联系电话长度不能超过 64 个字符")
    private String contactPhone;

    /** WhatsApp 联系方式或号码，可选 */
    @Size(max = 64, message = "WhatsApp 长度不能超过 64 个字符")
    private String whatsapp;

    /** 公司或工厂地址，可选 */
    @Size(max = 255, message = "地址长度不能超过 255 个字符")
    private String address;

    /** 访客站默认语言代码（如 en），可选 */
    @Size(max = 16, message = "默认语言代码长度不能超过 16 个字符")
    private String defaultLanguage;

    /** 站点时区（如 Asia/Shanghai），可选 */
    @Size(max = 64, message = "时区长度不能超过 64 个字符")
    private String timezone;

    public String getBrandName() {
        return brandName;
    }

    public void setBrandName(String brandName) {
        this.brandName = brandName;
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

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getWhatsapp() {
        return whatsapp;
    }

    public void setWhatsapp(String whatsapp) {
        this.whatsapp = whatsapp;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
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
}
