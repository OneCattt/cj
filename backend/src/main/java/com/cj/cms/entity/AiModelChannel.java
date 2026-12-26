package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台 AI 模型渠道配置实体，对应表 {@code ai_model_channel}（Issue #52 · Q9、Q22、Q50）。
 * {@code apiKeySecret} 仅在服务端使用，任何视图与日志均不得返回明文密钥。
 */
@TableName("ai_model_channel")
public class AiModelChannel {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 场景编码：BLOCK_EDIT、PAGE_OPTIMIZE、SITE_VISUAL、SITE_GENERATE、IMAGE_GEN、TRANSLATE */
    private String sceneCode;
    /** 渠道名称 */
    private String name;
    /** 模型提供方 */
    private String provider;
    /** 模型标识 */
    private String modelName;
    /** 上游接口地址 */
    private String endpointUrl;
    /** 服务端保存的 API 密钥（绝不外显） */
    private String apiKeySecret;
    /** 单次超时秒数 */
    private Integer timeoutSeconds;
    /** 平台单次实际成本（USD） */
    private BigDecimal costPerCallUsd;
    /** 向客户扣减积分单价 */
    private Long creditsPerCall;
    /** 是否启用：0 停用，1 启用 */
    private Integer enabled;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
    public String getApiKeySecret() { return apiKeySecret; }
    public void setApiKeySecret(String apiKeySecret) { this.apiKeySecret = apiKeySecret; }
    public Integer getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(Integer timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    public BigDecimal getCostPerCallUsd() { return costPerCallUsd; }
    public void setCostPerCallUsd(BigDecimal costPerCallUsd) { this.costPerCallUsd = costPerCallUsd; }
    public Long getCreditsPerCall() { return creditsPerCall; }
    public void setCreditsPerCall(Long creditsPerCall) { this.creditsPerCall = creditsPerCall; }
    public Integer getEnabled() { return enabled; }
    public void setEnabled(Integer enabled) { this.enabled = enabled; }
    public Long getUpdateUserId() { return updateUserId; }
    public void setUpdateUserId(Long updateUserId) { this.updateUserId = updateUserId; }
    public Long getCreateUserId() { return createUserId; }
    public void setCreateUserId(Long createUserId) { this.createUserId = createUserId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
}
