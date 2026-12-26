package com.cj.cms.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * 更新站点启用语言列表请求（Issue #60）。
 */
public class UpdateSiteLanguagesRequest {

    /** 期望启用的语言编码列表（必须包含站点默认语言，总数不超过上限） */
    @NotEmpty(message = "至少需启用站点默认语言")
    private List<String> langCodes;

    public List<String> getLangCodes() { return langCodes; }
    public void setLangCodes(List<String> langCodes) { this.langCodes = langCodes; }
}
