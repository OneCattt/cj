package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * AI 优化当前页面（#54）与刷新整站视觉（#55）通用请求参数。
 */
public class CreateAiPageOrVisualRequest {

    /** 页面优化时的当前草稿版本号（页面优化必填，整站视觉可空） */
    private Integer baseDraftVersion;

    /** 优化指令或期望视觉风格描述 */
    @NotBlank(message = "优化指令不能为空")
    @Size(max = 800, message = "指令不能超过 800 个字符")
    private String instruction;

    /** 可选视觉风格偏好：industrial-blue、minimal-slate、warm-craft、emerald-tech */
    @Size(max = 64, message = "风格标识不能超过 64 个字符")
    private String stylePreference;

    /** 工作空间内幂等键 */
    @NotBlank(message = "请求幂等键不能为空")
    @Size(max = 128, message = "幂等键不能超过 128 个字符")
    private String requestKey;

    /** 可选：模拟失败 */
    private Boolean simulateFailure = Boolean.FALSE;

    public Integer getBaseDraftVersion() { return baseDraftVersion; }
    public void setBaseDraftVersion(Integer baseDraftVersion) { this.baseDraftVersion = baseDraftVersion; }
    public String getInstruction() { return instruction; }
    public void setInstruction(String instruction) { this.instruction = instruction; }
    public String getStylePreference() { return stylePreference; }
    public void setStylePreference(String stylePreference) { this.stylePreference = stylePreference; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public Boolean getSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(Boolean simulateFailure) { this.simulateFailure = simulateFailure; }
}
