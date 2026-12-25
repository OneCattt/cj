package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员创建或更新建站模板请求参数（Issue #44 · Q5、Q22）。
 */
public class SaveSiteTemplateRequest {

    /** 模板唯一编码（创建时必填），长度 1~64 */
    @Size(max = 64, message = "模板编码不能超过 64 个字符")
    private String code;

    /** 模板名称，非空 */
    @NotBlank(message = "请输入模板名称")
    @Size(max = 128, message = "模板名称不能超过 128 个字符")
    private String name;

    /** 所属行业，非空 */
    @NotBlank(message = "请输入所属行业")
    @Size(max = 64, message = "所属行业不能超过 64 个字符")
    private String industry;

    /** 模板简介，可选 */
    @Size(max = 512, message = "简介不能超过 512 个字符")
    private String description;

    /** 主题配色与字体 JSON，非空 */
    @NotBlank(message = "主题配置不能为空")
    private String themeConfigJson;

    /** 页面与区块快照 JSON 数组，非空 */
    @NotBlank(message = "页面快照不能为空")
    private String pagesSnapshotJson;

    /** 模板状态：ACTIVE 或 DISABLED，默认 ACTIVE */
    private String status = "ACTIVE";

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getThemeConfigJson() { return themeConfigJson; }
    public void setThemeConfigJson(String themeConfigJson) { this.themeConfigJson = themeConfigJson; }
    public String getPagesSnapshotJson() { return pagesSnapshotJson; }
    public void setPagesSnapshotJson(String pagesSnapshotJson) { this.pagesSnapshotJson = pagesSnapshotJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
