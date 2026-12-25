package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 新建站点自定义页面请求参数（Issue #26、#27）。
 */
public class CreateSitePageRequest {

    /** 页面标题，非空，长度 1~128 */
    @NotBlank(message = "请输入页面标题")
    @Size(max = 128, message = "页面标题长度不能超过 128 个字符")
    private String title;

    /** 页面访问路径（以 / 开头，同站点内唯一且不得与重定向源路径冲突），非空 */
    @NotBlank(message = "请输入页面路径")
    @Size(max = 255, message = "页面路径长度不能超过 255 个字符")
    private String path;

    /** 可选初始草稿区块 JSON 数组，留空时生成默认首屏区块 */
    private String draftBlocksJson;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getDraftBlocksJson() {
        return draftBlocksJson;
    }

    public void setDraftBlocksJson(String draftBlocksJson) {
        this.draftBlocksJson = draftBlocksJson;
    }
}
