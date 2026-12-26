package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * AI 生成与编辑任务持久化视图响应（Issues #53–#59 · Q14、Q19、Q37、Q57）。
 */
public class AiTaskResponse {

    /** 任务主键 ID */
    private String id;
    /** 所属工作空间 ID */
    private String workspaceId;
    /** 关联站点 ID（可空） */
    private String siteId;
    /** 关联页面 ID（可空） */
    private String pageId;
    /** 目标选中区块 ID（可空） */
    private String blockId;
    /** 发起时的页面草稿版本号（可空） */
    private Integer baseDraftVersion;
    /** 任务类型：BLOCK_EDIT、PAGE_OPTIMIZE、SITE_VISUAL、HOME_GENERATE、SITE_GENERATE、IMAGE_GEN */
    private String taskType;
    /** 工作空间内幂等键 */
    private String requestKey;
    /** 任务状态：RUNNING、WAITING_REVIEW、APPLIED、DISCARDED、FAILED、TIMED_OUT */
    private String status;
    /** 预占积分 */
    private long reservedCredits;
    /** 已结算积分 */
    private long settledCredits;
    /** 已释放退回积分 */
    private long releasedCredits;
    /** 用户指令 */
    private String promptText;
    /** 结构化变更方案或生成结果 JSON */
    private String proposalJson;
    /** 失败或超时说明 */
    private String errorMessage;
    /** 是否为本次调用新创建（false 表示命中幂等键复用了既有任务） */
    private boolean newlyCreated;
    /** 当前工作空间最新可用积分余额 */
    private long workspaceCreditBalance;
    /** 当前工作空间最新预占积分总额 */
    private long workspaceCreditReserved;
    /** 超时截止时间（UTC） */
    private LocalDateTime timeoutAt;
    /** 终态时间（UTC） */
    private LocalDateTime completedAt;
    /** 创建时间（UTC） */
    private LocalDateTime createTime;
    /** 更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(String workspaceId) { this.workspaceId = workspaceId; }
    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }
    public String getPageId() { return pageId; }
    public void setPageId(String pageId) { this.pageId = pageId; }
    public String getBlockId() { return blockId; }
    public void setBlockId(String blockId) { this.blockId = blockId; }
    public Integer getBaseDraftVersion() { return baseDraftVersion; }
    public void setBaseDraftVersion(Integer baseDraftVersion) { this.baseDraftVersion = baseDraftVersion; }
    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getReservedCredits() { return reservedCredits; }
    public void setReservedCredits(long reservedCredits) { this.reservedCredits = reservedCredits; }
    public long getSettledCredits() { return settledCredits; }
    public void setSettledCredits(long settledCredits) { this.settledCredits = settledCredits; }
    public long getReleasedCredits() { return releasedCredits; }
    public void setReleasedCredits(long releasedCredits) { this.releasedCredits = releasedCredits; }
    public String getPromptText() { return promptText; }
    public void setPromptText(String promptText) { this.promptText = promptText; }
    public String getProposalJson() { return proposalJson; }
    public void setProposalJson(String proposalJson) { this.proposalJson = proposalJson; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public boolean isNewlyCreated() { return newlyCreated; }
    public void setNewlyCreated(boolean newlyCreated) { this.newlyCreated = newlyCreated; }
    public long getWorkspaceCreditBalance() { return workspaceCreditBalance; }
    public void setWorkspaceCreditBalance(long workspaceCreditBalance) { this.workspaceCreditBalance = workspaceCreditBalance; }
    public long getWorkspaceCreditReserved() { return workspaceCreditReserved; }
    public void setWorkspaceCreditReserved(long workspaceCreditReserved) { this.workspaceCreditReserved = workspaceCreditReserved; }
    public LocalDateTime getTimeoutAt() { return timeoutAt; }
    public void setTimeoutAt(LocalDateTime timeoutAt) { this.timeoutAt = timeoutAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
