package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 人工校订页面译文请求参数（Issue #62）。
 */
public class UpdateManualTranslationRequest {

    /** 校订后的译文页面标题 */
    @NotBlank(message = "译文标题不能为空")
    @Size(max = 255, message = "译文标题不能超过 255 个字符")
    private String translatedTitle;

    /** 校订后的译文区块 JSON */
    @NotBlank(message = "译文区块 JSON 不能为空")
    private String translatedBlocksJson;

    public String getTranslatedTitle() { return translatedTitle; }
    public void setTranslatedTitle(String translatedTitle) { this.translatedTitle = translatedTitle; }
    public String getTranslatedBlocksJson() { return translatedBlocksJson; }
    public void setTranslatedBlocksJson(String translatedBlocksJson) { this.translatedBlocksJson = translatedBlocksJson; }
}
