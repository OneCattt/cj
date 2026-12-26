package com.cj.cms.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * 平台管理员保存 AI 模型渠道配置的请求参数（Issue #52 · Q9、Q22、Q50）。
 */
public class SaveAiModelChannelRequest {

    /** 渠道显示名称 */
    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 128, message = "渠道名称不能超过 128 个字符")
    private String name;

    /** 模型提供方，如 PLATFORM_GATEWAY、OPENAI_COMPATIBLE */
    @NotBlank(message = "模型提供方不能为空")
    @Size(max = 64, message = "模型提供方不能超过 64 个字符")
    private String provider;

    /** 模型标识 */
    @NotBlank(message = "模型标识不能为空")
    @Size(max = 128, message = "模型标识不能超过 128 个字符")
    private String modelName;

    /** 上游接口地址 */
    @Size(max = 512, message = "接口地址不能超过 512 个字符")
    private String endpointUrl;

    /** 新 API 密钥（可选；留空时保留原有服务端密钥，绝不回传明文） */
    @Size(max = 512, message = "密钥长度不能超过 512 个字符")
    private String apiKeySecret;

    /** 单次超时秒数，范围 5–300 秒 */
    @NotNull(message = "超时秒数不能为空")
    @Min(value = 5, message = "超时秒数不能小于 5 秒")
    @Max(value = 300, message = "超时秒数不能超过 300 秒")
    private Integer timeoutSeconds;

    /** 平台单次实际成本估算（USD） */
    @NotNull(message = "实际成本不能为空")
    @DecimalMin(value = "0.0000", message = "实际成本不能为负数")
    private BigDecimal costPerCallUsd;

    /** 向客户结算的积分单价 */
    @NotNull(message = "客户积分单价不能为空")
    @Min(value = 0, message = "客户积分单价不能为负数")
    private Long creditsPerCall;

    /** 是否启用：true 启用，false 停用 */
    private Boolean enabled = Boolean.TRUE;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }
    public String getApiKeySecret() { return apiKeySecret; }
    public void setApiKeySecret(String apiKeySecret) { this.apiKeySecret = apiKeySecret; }
    public Integer getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(Integer timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    public BigDecimal getCostPerCallUsd() { return costPerCallUsd; }
    public void setCostPerCallUsd(BigDecimal costPerCallUsd) { this.costPerCallUsd = costPerCallUsd; }
    public Long getCreditsPerCall() { return creditsPerCall; }
    public void setCreditsPerCall(Long creditsPerCall) { this.creditsPerCall = creditsPerCall; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
}
