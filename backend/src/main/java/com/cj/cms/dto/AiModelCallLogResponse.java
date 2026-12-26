package com.cj.cms.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 模型调用与成本日志响应（Issue #52 · Q9、Q50）。
 * 分别展示平台实际成本（USD）与客户结算积分，所有文本字段均已脱敏。
 */
public class AiModelCallLogResponse {

    /** 日志明细列表 */
    private List<CallLogItem> items;
    /** 汇总调用总次数 */
    private long totalCalls;
    /** 汇总失败/超时次数 */
    private long failedCalls;
    /** 汇总平台实际成本（USD） */
    private BigDecimal totalActualCostUsd;
    /** 汇总客户结算总积分 */
    private long totalChargedCredits;

    public List<CallLogItem> getItems() { return items; }
    public void setItems(List<CallLogItem> items) { this.items = items; }
    public long getTotalCalls() { return totalCalls; }
    public void setTotalCalls(long totalCalls) { this.totalCalls = totalCalls; }
    public long getFailedCalls() { return failedCalls; }
    public void setFailedCalls(long failedCalls) { this.failedCalls = failedCalls; }
    public BigDecimal getTotalActualCostUsd() { return totalActualCostUsd; }
    public void setTotalActualCostUsd(BigDecimal totalActualCostUsd) { this.totalActualCostUsd = totalActualCostUsd; }
    public long getTotalChargedCredits() { return totalChargedCredits; }
    public void setTotalChargedCredits(long totalChargedCredits) { this.totalChargedCredits = totalChargedCredits; }

    /** 单条模型调用日志 */
    public static class CallLogItem {
        /** 日志主键 ID */
        private String id;
        /** 链路追踪 ID */
        private String traceId;
        /** 关联 AI 任务 ID（可空） */
        private String taskId;
        /** 命中模型渠道 ID */
        private String channelId;
        /** 场景编码 */
        private String sceneCode;
        /** 工作空间 ID（平台试调用可空） */
        private String workspaceId;
        /** 站点 ID（可空） */
        private String siteId;
        /** 模型提供方 */
        private String provider;
        /** 模型名称 */
        private String modelName;
        /** 脱敏请求摘要 */
        private String requestSummary;
        /** 脱敏响应摘要 */
        private String responseSummary;
        /** 调用状态：SUCCESS、FAILED、TIMEOUT */
        private String status;
        /** 耗时（毫秒） */
        private long durationMs;
        /** 平台实际成本（USD） */
        private BigDecimal actualCostUsd;
        /** 客户结算积分 */
        private long chargedCredits;
        /** 异常类型 */
        private String errorType;
        /** 脱敏错误信息 */
        private String errorMessage;
        /** 记录时间（UTC） */
        private LocalDateTime createTime;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getTraceId() { return traceId; }
        public void setTraceId(String traceId) { this.traceId = traceId; }
        public String getTaskId() { return taskId; }
        public void setTaskId(String taskId) { this.taskId = taskId; }
        public String getChannelId() { return channelId; }
        public void setChannelId(String channelId) { this.channelId = channelId; }
        public String getSceneCode() { return sceneCode; }
        public void setSceneCode(String sceneCode) { this.sceneCode = sceneCode; }
        public String getWorkspaceId() { return workspaceId; }
        public void setWorkspaceId(String workspaceId) { this.workspaceId = workspaceId; }
        public String getSiteId() { return siteId; }
        public void setSiteId(String siteId) { this.siteId = siteId; }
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
        public long getDurationMs() { return durationMs; }
        public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
        public BigDecimal getActualCostUsd() { return actualCostUsd; }
        public void setActualCostUsd(BigDecimal actualCostUsd) { this.actualCostUsd = actualCostUsd; }
        public long getChargedCredits() { return chargedCredits; }
        public void setChargedCredits(long chargedCredits) { this.chargedCredits = chargedCredits; }
        public String getErrorType() { return errorType; }
        public void setErrorType(String errorType) { this.errorType = errorType; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        public LocalDateTime getCreateTime() { return createTime; }
        public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    }
}
