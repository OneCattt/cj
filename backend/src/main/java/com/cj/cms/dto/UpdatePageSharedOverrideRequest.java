package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 更新单页公共区块覆盖策略请求参数（Issue #31 · Q38）。
 */
public class UpdatePageSharedOverrideRequest {

    /** 覆盖模式：FOLLOW（跟随全站）、HIDDEN（单页隐藏）、DETACHED（解除关联独立编辑） */
    @NotBlank(message = "请指定覆盖模式")
    private String overrideMode;

    /** DETACHED 模式下的单页独立配置 JSON，留空时自动复制当前公共区块配置 */
    private String detachedConfigJson;

    public String getOverrideMode() { return overrideMode; }
    public void setOverrideMode(String overrideMode) { this.overrideMode = overrideMode; }
    public String getDetachedConfigJson() { return detachedConfigJson; }
    public void setDetachedConfigJson(String detachedConfigJson) { this.detachedConfigJson = detachedConfigJson; }
}
