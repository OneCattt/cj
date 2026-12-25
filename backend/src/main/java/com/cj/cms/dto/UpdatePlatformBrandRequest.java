package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员更新平台品牌配置请求参数（Issue #13 · Q52）。
 * 修改平台品牌仅作用于管理平台，绝不覆盖客户独立站品牌信息。
 */
public class UpdatePlatformBrandRequest {

    /** 平台显示名称，非空，长度 1~128 */
    @NotBlank(message = "请输入平台名称")
    @Size(max = 128, message = "平台名称长度不能超过 128 个字符")
    private String platformName;

    /** 平台 Logo 图片 URL（仅允许 http/https 或站内相对路径），可选 */
    @Size(max = 512, message = "Logo 地址长度不能超过 512 个字符")
    private String logoUrl;

    /** 平台版权信息，可选 */
    @Size(max = 255, message = "版权信息长度不能超过 255 个字符")
    private String copyrightText;

    /** 平台主域名，可选 */
    @Size(max = 160, message = "平台域名长度不能超过 160 个字符")
    private String platformDomain;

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
}
