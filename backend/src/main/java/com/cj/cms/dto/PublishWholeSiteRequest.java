package com.cj.cms.dto;

import jakarta.validation.constraints.Size;

/**
 * 确认执行整站联合发布的请求参数（Issue #28）。
 */
public class PublishWholeSiteRequest {

    /** 发布备注，可选 */
    @Size(max = 255, message = "发布备注不能超过 255 个字符")
    private String releaseNote;

    /** 是否将未上线的依赖（产品、文章、公共区块、表单、品牌）一并联合发布，默认 true */
    private boolean includeDependencies = true;

    public String getReleaseNote() { return releaseNote; }
    public void setReleaseNote(String releaseNote) { this.releaseNote = releaseNote; }
    public boolean isIncludeDependencies() { return includeDependencies; }
    public void setIncludeDependencies(boolean includeDependencies) { this.includeDependencies = includeDependencies; }
}
