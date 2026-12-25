package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 保存全站公共区块（页眉/页脚）草稿的请求参数（Issue #31 · Q38）。
 */
public class SaveSharedBlockRequest {

    /** 公共区块名称，非空 */
    @NotBlank(message = "请输入公共区块名称")
    @Size(max = 128, message = "名称不能超过 128 个字符")
    private String name;

    /** 公共区块配置 JSON，非空 */
    @NotBlank(message = "公共区块配置不能为空")
    private String draftConfigJson;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDraftConfigJson() { return draftConfigJson; }
    public void setDraftConfigJson(String draftConfigJson) { this.draftConfigJson = draftConfigJson; }
}
