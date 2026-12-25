package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 保存或更新站点主题预设请求参数（Issue #26 · Q33）。
 */
public class SaveThemePresetRequest {

    /** 主题预设名称，非空，长度 1~128 */
    @NotBlank(message = "请输入主题预设名称")
    @Size(max = 128, message = "主题预设名称长度不能超过 128 个字符")
    private String name;

    /** 主题配置 JSON（包含 primaryColor、accentColor、fontFamily、surfaceColor 等），非空 */
    @NotBlank(message = "主题配置不能为空")
    private String themeConfigJson;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }
}
