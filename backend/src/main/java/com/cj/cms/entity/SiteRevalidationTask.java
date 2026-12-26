package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 访客站按需缓存刷新任务持久化实体，对应表 {@code site_revalidation_task}（Issue #79）。
 * 记录目标缓存版本号、尝试次数、超时时间与终态；旧版本任务晚到时自动标记 {@code SKIPPED_STALE} 绝不覆盖新版本。
 */
@TableName("site_revalidation_task")
public class SiteRevalidationTask {

    /** 主键 ID（雪花算法），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 目标站点缓存版本号（原子递增），非空 */
    private Long targetEpoch;

    /** 触发原因（如 PRODUCT_PUBLISH、PAGE_PUBLISH、SITE_SUSPEND、DOMAIN_UNBIND），非空 */
    private String triggerReason;

    /** 受影响的规范公开路径列表 JSON，可空 */
    private String pathsJson;

    /** 任务状态：PENDING、RUNNING、SUCCEEDED、FAILED、SKIPPED_STALE */
    private String status;

    /** 已尝试执行次数，默认 0 */
    private Integer attemptCount;

    /** 最近一次失败或跳过原因，默认空串 */
    private String lastError;

    /** 超时判定时刻（UTC），用于重启恢复卡死任务 */
    private LocalDateTime timeoutAt;

    /** 终态完成时刻（UTC） */
    private LocalDateTime completedAt;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    /** 修改时间（UTC） */
    private LocalDateTime updateTime;

    /** 删除标记 0：未删除 1：删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getTargetEpoch() { return targetEpoch; }
    public void setTargetEpoch(Long targetEpoch) { this.targetEpoch = targetEpoch; }
    public String getTriggerReason() { return triggerReason; }
    public void setTriggerReason(String triggerReason) { this.triggerReason = triggerReason; }
    public String getPathsJson() { return pathsJson; }
    public void setPathsJson(String pathsJson) { this.pathsJson = pathsJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getAttemptCount() { return attemptCount; }
    public void setAttemptCount(Integer attemptCount) { this.attemptCount = attemptCount; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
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
