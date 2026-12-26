package com.cj.cms.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AI 背景配图预估与生成请求参数（Issue #57 · Q35、Q41）。
 * AI 生成图仅作为视觉背景，绝不冒充真实产品、工厂或认证，且必须先确认张数与预估积分。
 */
public class CreateAiImageGenRequest {

    /** 背景风格描述 */
    @Size(max = 500, message = "背景描述不能超过 500 个字符")
    private String prompt;

    /** 生成张数（1–4 张） */
    @Min(value = 1, message = "生成张数至少为 1 张")
    @Max(value = 4, message = "单次最多生成 4 张背景图")
    private int imageCount = 1;

    /** 色调风格：industrial-blue、minimal-slate、warm-craft、emerald-tech */
    @Size(max = 64, message = "色调标识不能超过 64 个字符")
    private String styleTone;

    /** 是否跳过 AI 生图（为 true 时直接跳过，严格消耗 0 积分） */
    private Boolean skipGeneration = Boolean.FALSE;

    /** 是否已确认张数与预估积分（非跳过模式必须为 true） */
    private Boolean confirmed = Boolean.FALSE;

    /** 工作空间内幂等键（跳过模式可为空） */
    @Size(max = 128, message = "幂等键不能超过 128 个字符")
    private String requestKey;

    /** 可选：模拟模型失败 */
    private Boolean simulateFailure = Boolean.FALSE;

    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public int getImageCount() { return imageCount; }
    public void setImageCount(int imageCount) { this.imageCount = imageCount; }
    public String getStyleTone() { return styleTone; }
    public void setStyleTone(String styleTone) { this.styleTone = styleTone; }
    public Boolean getSkipGeneration() { return skipGeneration; }
    public void setSkipGeneration(Boolean skipGeneration) { this.skipGeneration = skipGeneration; }
    public Boolean getConfirmed() { return confirmed; }
    public void setConfirmed(Boolean confirmed) { this.confirmed = confirmed; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public Boolean getSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(Boolean simulateFailure) { this.simulateFailure = simulateFailure; }
}
