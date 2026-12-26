package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 确认应用 AI 结构化方案的请求参数（Issues #53–#56）。
 */
public class ApplyAiTaskRequest {

    /** 当前在 Puck 中选中的区块 ID（仅 BLOCK_EDIT 校验：若已切换区块则阻止覆盖） */
    @Size(max = 128, message = "区块 ID 不能超过 128 个字符")
    private String currentSelectedBlockId;

    /** 期望的当前草稿版本号（若与服务端最新版本不一致则 409 拒绝覆盖） */
    private Integer expectedDraftVersion;

    /** 整站视觉应用时是否立即切换为活动主题（默认 false，仅保存草稿主题预设，不改动线上样式） */
    private Boolean activateThemePreset = Boolean.FALSE;

    public String getCurrentSelectedBlockId() { return currentSelectedBlockId; }
    public void setCurrentSelectedBlockId(String currentSelectedBlockId) { this.currentSelectedBlockId = currentSelectedBlockId; }
    public Integer getExpectedDraftVersion() { return expectedDraftVersion; }
    public void setExpectedDraftVersion(Integer expectedDraftVersion) { this.expectedDraftVersion = expectedDraftVersion; }
    public Boolean getActivateThemePreset() { return activateThemePreset; }
    public void setActivateThemePreset(Boolean activateThemePreset) { this.activateThemePreset = activateThemePreset; }
}
