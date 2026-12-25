package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 保存区块设计到工作空间“我的区块”库请求参数（Issue #32 · Q40）。
 */
public class SaveWorkspaceBlockRequest {

    /** 来源站点 ID（可选，用于识别跨站插入） */
    private Long sourceSiteId;

    /** 设计名称，非空 */
    @NotBlank(message = "请输入设计名称")
    @Size(max = 128, message = "设计名称不能超过 128 个字符")
    private String name;

    /** 分类名称，默认 custom */
    @Size(max = 64, message = "分类名称不能超过 64 个字符")
    private String category;

    /** 区块结构 JSON 对象，非空 */
    @NotBlank(message = "区块结构不能为空")
    private String blockJson;

    /** 预览摘要文案，可选 */
    @Size(max = 255, message = "预览摘要不能超过 255 个字符")
    private String previewSummary;

    public Long getSourceSiteId() { return sourceSiteId; }
    public void setSourceSiteId(Long sourceSiteId) { this.sourceSiteId = sourceSiteId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getBlockJson() { return blockJson; }
    public void setBlockJson(String blockJson) { this.blockJson = blockJson; }
    public String getPreviewSummary() { return previewSummary; }
    public void setPreviewSummary(String previewSummary) { this.previewSummary = previewSummary; }
}
