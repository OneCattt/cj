package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 客户在工作空间内使用建站模板创建站点的请求参数（Q5、Q25、Q53）。
 */
public class CreateSiteRequest {

    /** 站点名称，非空，长度 1~128 */
    @NotBlank(message = "请输入站点名称")
    @Size(max = 128, message = "站点名称长度不能超过 128 个字符")
    private String name;

    /** 建站模板编码，可为空；为空时自动使用平台默认模板（default-export） */
    @Size(max = 64, message = "模板编码长度不能超过 64 个字符")
    private String templateCode;

    /** 可选指定模板版本号；留空时使用模板当前最新版本（Issue #44） */
    private Integer templateVersion;

    /** 访客站默认语言代码，可为空；默认 en（Q59） */
    @Size(max = 16, message = "默认语言代码长度不能超过 16 个字符")
    private String defaultLanguage;

    /** 站点时区，可为空；默认 Asia/Shanghai（Q59） */
    @Size(max = 64, message = "站点时区长度不能超过 64 个字符")
    private String timezone;

    /** 建站幂等请求键，可为空；重复提交相同请求键时返回已建站点且不重复占用名额 */
    @Size(max = 128, message = "幂等请求键长度不能超过 128 个字符")
    private String requestKey;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTemplateCode() {
        return templateCode;
    }

    public void setTemplateCode(String templateCode) {
        this.templateCode = templateCode;
    }

    public Integer getTemplateVersion() {
        return templateVersion;
    }

    public void setTemplateVersion(Integer templateVersion) {
        this.templateVersion = templateVersion;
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

    public String getRequestKey() {
        return requestKey;
    }

    public void setRequestKey(String requestKey) {
        this.requestKey = requestKey;
    }
}
