package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 站点手动续期流水视图对象（Issue #12 · Q56）。
 */
public class SiteRenewalRecordResponse {

    /** 续期流水主键 ID */
    private String id;

    /** 所属工作空间 ID */
    private String workspaceId;

    /** 所属站点 ID */
    private String siteId;

    /** 幂等请求键 */
    private String requestKey;

    /** 续期周期单位：MONTH、YEAR */
    private String periodUnit;

    /** 续期数量 */
    private int periodCount;

    /** 原到期时间（UTC） */
    private LocalDateTime previousExpireTime;

    /** 实际续期时刻（UTC） */
    private LocalDateTime renewedAt;

    /** 起算规则：FROM_PREVIOUS_EXPIRE、FROM_RENEWED_AT */
    private String baseTimeRule;

    /** 新到期时间（UTC） */
    private LocalDateTime newExpireTime;

    /** 操作人账号 */
    private String operatorUsername;

    /** 备注 */
    private String remark;

    /** 站点续期后的服务状态（若含手工停服或回收站则不自动变为 ACTIVE） */
    private String siteServiceStatus;

    /** 本次请求是否为新入账续期；false 表示命中幂等防重未重复延长 */
    private boolean newlyCreated;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public void setRequestKey(String requestKey) {
        this.requestKey = requestKey;
    }

    public String getPeriodUnit() {
        return periodUnit;
    }

    public void setPeriodUnit(String periodUnit) {
        this.periodUnit = periodUnit;
    }

    public int getPeriodCount() {
        return periodCount;
    }

    public void setPeriodCount(int periodCount) {
        this.periodCount = periodCount;
    }

    public LocalDateTime getPreviousExpireTime() {
        return previousExpireTime;
    }

    public void setPreviousExpireTime(LocalDateTime previousExpireTime) {
        this.previousExpireTime = previousExpireTime;
    }

    public LocalDateTime getRenewedAt() {
        return renewedAt;
    }

    public void setRenewedAt(LocalDateTime renewedAt) {
        this.renewedAt = renewedAt;
    }

    public String getBaseTimeRule() {
        return baseTimeRule;
    }

    public void setBaseTimeRule(String baseTimeRule) {
        this.baseTimeRule = baseTimeRule;
    }

    public LocalDateTime getNewExpireTime() {
        return newExpireTime;
    }

    public void setNewExpireTime(LocalDateTime newExpireTime) {
        this.newExpireTime = newExpireTime;
    }

    public String getOperatorUsername() {
        return operatorUsername;
    }

    public void setOperatorUsername(String operatorUsername) {
        this.operatorUsername = operatorUsername;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getSiteServiceStatus() {
        return siteServiceStatus;
    }

    public void setSiteServiceStatus(String siteServiceStatus) {
        this.siteServiceStatus = siteServiceStatus;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }
}
