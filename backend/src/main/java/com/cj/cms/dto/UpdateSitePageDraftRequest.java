package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 保存站点页面草稿的请求参数。
 * 保存操作仅更新草稿内容，不改变访客线上可见的已发布版本（Q6）。
 */
public class UpdateSitePageDraftRequest {

    /** 草稿页面标题，非空，长度 1~128 */
    @NotBlank(message = "请输入页面标题")
    @Size(max = 128, message = "页面标题长度不能超过 128 个字符")
    private String title;

    /** 草稿区块 JSON 数组字符串，非空，不得包含可执行脚本 */
    @NotBlank(message = "区块配置不能为空")
    private String draftBlocksJson;

    /** 期望的草稿乐观锁版本号（可选）；传入时与服务端不一致返回 409 防止旧窗口覆盖新草稿（#24） */
    private Integer expectedDraftVersion;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDraftBlocksJson() {
        return draftBlocksJson;
    }

    public void setDraftBlocksJson(String draftBlocksJson) {
        this.draftBlocksJson = draftBlocksJson;
    }

    public Integer getExpectedDraftVersion() {
        return expectedDraftVersion;
    }

    public void setExpectedDraftVersion(Integer expectedDraftVersion) {
        this.expectedDraftVersion = expectedDraftVersion;
    }
}
