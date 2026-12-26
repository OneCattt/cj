package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * AI 模型调用与成本日志持久化实体，对应表 {@code ai_model_call_log}（Issue #52 · Q9、Q50）。
 * 分别记录平台实际成本（USD）与客户结算积分，失败记录定位到任务且不含明文密钥。
 */
@TableName("ai_model_call_log")
public class AiModelCallLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 链路追踪 ID */
    private String traceId;
    /** 关联 AI 任务 ID（可空） */
    private Long taskId;
    /** 命中模型渠道 ID */
    private Long channelId;
    /** 场景编码 */
    private String sceneCode;
    /** 所属工作空间 ID（平台试调用可空） */
    private Long workspaceId;
    /** 关联站点 ID（可空） */
    private Long siteId;
    /** 模型提供方 */
    private String provider;
    /** 模型名称 */
    private String modelName;
    /** 脱敏请求摘要 */
    private String requestSummary;
    /** 脱敏响应摘要 */
    private String responseSummary;
    /** 状态：SUCCESS、FAILED、TIMEOUT */
    private String status;
    /** 耗时（毫秒） */
    private Long durationMs;
    /** 平台实际成本（USD） */
    private BigDecimal actualCostUsd;
    /** 客户结算积分 */
    private Long chargedCredits;
    /** 异常类型 */
    private String errorType;
    /** 脱敏错误信息（不含明文密钥） */
    private String errorMessage;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public Long getChannelId() { return channelId; }
    public void setChannelId(Long channelId) { this.channelId = channelId; }
    public String getSceneCode() { return sceneCode; }
    public void setSceneCode(String sceneCode) { this.sceneCode = sceneCode; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getRequestSummary() { return requestSummary; }
    public void setRequestSummary(String requestSummary) { this.requestSummary = requestSummary; }
    public String getResponseSummary() { return responseSummary; }
    public void setResponseSummary(String responseSummary) { this.responseSummary = responseSummary; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public BigDecimal getActualCostUsd() { return actualCostUsd; }
    public void setActualCostUsd(BigDecimal actualCostUsd) { this.actualCostUsd = actualCostUsd; }
    public Long getChargedCredits() { return chargedCredits; }
    public void setChargedCredits(Long chargedCredits) { this.chargedCredits = chargedCredits; }
    public String getErrorType() { return errorType; }
    public void setErrorType(String errorType) { this.errorType = errorType; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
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
