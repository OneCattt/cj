package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 发布增量翻译与失败重试任务实体，对应表 {@code site_translation_task}（Issues #61–#62）。
 */
@TableName("site_translation_task")
public class SiteTranslationTask {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 所属站点 ID */
    private Long siteId;
    /** 所属页面 ID */
    private Long pageId;
    /** 源文发布版本号 */
    private Integer sourceVersionNo;
    /** 幂等请求键 */
    private String requestKey;
    /** 任务模式：PUBLISH_INCREMENTAL、RETRY_FAILED */
    private String taskMode;
    /** 状态：COMPLETED、PARTIAL_FAILED、FAILED、SKIPPED_INSUFFICIENT_CREDITS */
    private String status;
    /** 源文估算字词数 */
    private Integer wordCount;
    /** 目标语言总数 */
    private Integer targetLangCount;
    /** 成功语言 JSON 数组 */
    private String succeededLangsJson;
    /** 失败语言 JSON 数组 */
    private String failedLangsJson;
    /** 预占总积分 */
    private Long reservedCredits;
    /** 已结算积分 */
    private Long settledCredits;
    /** 已释放退回积分 */
    private Long releasedCredits;
    /** 错误或跳过原因 */
    private String errorMessage;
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
    public Integer getSourceVersionNo() { return sourceVersionNo; }
    public void setSourceVersionNo(Integer sourceVersionNo) { this.sourceVersionNo = sourceVersionNo; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public String getTaskMode() { return taskMode; }
    public void setTaskMode(String taskMode) { this.taskMode = taskMode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getWordCount() { return wordCount; }
    public void setWordCount(Integer wordCount) { this.wordCount = wordCount; }
    public Integer getTargetLangCount() { return targetLangCount; }
    public void setTargetLangCount(Integer targetLangCount) { this.targetLangCount = targetLangCount; }
    public String getSucceededLangsJson() { return succeededLangsJson; }
    public void setSucceededLangsJson(String succeededLangsJson) { this.succeededLangsJson = succeededLangsJson; }
    public String getFailedLangsJson() { return failedLangsJson; }
    public void setFailedLangsJson(String failedLangsJson) { this.failedLangsJson = failedLangsJson; }
    public Long getReservedCredits() { return reservedCredits; }
    public void setReservedCredits(Long reservedCredits) { this.reservedCredits = reservedCredits; }
    public Long getSettledCredits() { return settledCredits; }
    public void setSettledCredits(Long settledCredits) { this.settledCredits = settledCredits; }
    public Long getReleasedCredits() { return releasedCredits; }
    public void setReleasedCredits(Long releasedCredits) { this.releasedCredits = releasedCredits; }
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
