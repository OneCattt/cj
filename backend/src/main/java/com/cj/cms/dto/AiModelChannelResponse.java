package com.cj.cms.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台 AI 模型渠道视图响应（Issue #52）。
 * 仅返回脱敏掩码 {@code apiKeyMasked} 与配置标记 {@code hasApiKey}，绝不返回明文密钥。
 */
public class AiModelChannelResponse {

    /** 渠道主键 ID */
    private String id;
    /** 场景编码 */
    private String sceneCode;
    /** 渠道名称 */
    private String name;
    /** 模型提供方 */
    private String provider;
    /** 模型标识 */
    private String modelName;
    /** 上游接口地址 */
    private String endpointUrl;
    /** 是否已配置服务端密钥 */
    private boolean hasApiKey;
    /** 脱敏密钥掩码（如 sk-****0001） */
    private String apiKeyMasked;
    /** 单次超时秒数 */
    private int timeoutSeconds;
    /** 平台单次实际成本（USD） */
    private BigDecimal costPerCallUsd;
    /** 客户单次积分单价 */
    private long creditsPerCall;
    /** 是否启用 */
    private boolean enabled;
    /** 最后更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSceneCode() { return sceneCode; }
    public void setSceneCode(String sceneCode) { this.sceneCode = sceneCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }
    public boolean isHasApiKey() { return hasApiKey; }
    public void setHasApiKey(boolean hasApiKey) { this.hasApiKey = hasApiKey; }
    public String getApiKeyMasked() { return apiKeyMasked; }
    public void setApiKeyMasked(String apiKeyMasked) { this.apiKeyMasked = apiKeyMasked; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    public BigDecimal getCostPerCallUsd() { return costPerCallUsd; }
    public void setCostPerCallUsd(BigDecimal costPerCallUsd) { this.costPerCallUsd = costPerCallUsd; }
    public long getCreditsPerCall() { return creditsPerCall; }
    public void setCreditsPerCall(long creditsPerCall) { this.creditsPerCall = creditsPerCall; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
