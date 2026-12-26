package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * AI 生成与编辑任务持久化实体，对应表 {@code ai_task}（Issues #53–#59 · Q14、Q19、Q37、Q57）。
 * 持久化草稿基准版本、预占/结算/释放积分及结构化方案，支持断连/重启后恢复与幂等重试。
 */
@TableName("ai_task")
public class AiTask {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 关联站点 ID */
    private Long siteId;
    /** 关联页面 ID */
    private Long pageId;
    /** 选中区块 ID */
    private String blockId;
    /** 发起任务时的页面草稿版本号（防旧回调覆盖新稿） */
    private Integer baseDraftVersion;
    /** 任务类型：BLOCK_EDIT、PAGE_OPTIMIZE、SITE_VISUAL、HOME_GENERATE、SITE_GENERATE、IMAGE_GEN */
    private String taskType;
    /** 工作空间内幂等键 */
    private String requestKey;
    /** 状态：RUNNING、WAITING_REVIEW、APPLIED、DISCARDED、FAILED、TIMED_OUT */
    private String status;
    /** 预占积分 */
    private Long reservedCredits;
    /** 已结算积分 */
    private Long settledCredits;
    /** 已释放积分 */
    private Long releasedCredits;
    /** 用户指令 */
    private String promptText;
    /** 输入快照 JSON */
    private String inputSnapshotJson;
    /** 结构化变更建议或生成结果 JSON */
    private String proposalJson;
    /** 失败或超时说明 */
    private String errorMessage;
    /** 超时截止时间（UTC） */
    private LocalDateTime timeoutAt;
    /** 终态完成时间（UTC） */
    private LocalDateTime completedAt;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getPageId() { return pageId; }
    public void setPageId(Long pageId) { this.pageId = pageId; }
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
    public Long getReservedCredits() { return reservedCredits; }
    public void setReservedCredits(Long reservedCredits) { this.reservedCredits = reservedCredits; }
    public Long getSettledCredits() { return settledCredits; }
    public void setSettledCredits(Long settledCredits) { this.settledCredits = settledCredits; }
    public Long getReleasedCredits() { return releasedCredits; }
    public void setReleasedCredits(Long releasedCredits) { this.releasedCredits = releasedCredits; }
    public String getPromptText() { return promptText; }
    public void setPromptText(String promptText) { this.promptText = promptText; }
    public String getInputSnapshotJson() { return inputSnapshotJson; }
    public void setInputSnapshotJson(String inputSnapshotJson) { this.inputSnapshotJson = inputSnapshotJson; }
    public String getProposalJson() { return proposalJson; }
    public void setProposalJson(String proposalJson) { this.proposalJson = proposalJson; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getTimeoutAt() { return timeoutAt; }
    public void setTimeoutAt(LocalDateTime timeoutAt) { this.timeoutAt = timeoutAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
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
