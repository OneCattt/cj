package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点手动续期流水实体，对应表 {@code site_renewal_record}（Issue #12 · Q56）。
 * 通过 {@code (site_id, request_key, is_deleted)} 唯一索引确保同一续期请求重复提交仅延长一次。
 */
@TableName("site_renewal_record")
public class SiteRenewalRecord {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 所属站点 ID，非空 */
    private Long siteId;

    /** 续期幂等请求键，同站点未删除唯一，非空 */
    private String requestKey;

    /** 续期周期单位，枚举值：MONTH（按月）、YEAR（按年） */
    private String periodUnit;

    /** 续期周期数量，正整数 */
    private Integer periodCount;

    /** 续期前原到期时间（UTC） */
    private LocalDateTime previousExpireTime;

    /** 实际续期时刻（UTC） */
    private LocalDateTime renewedAt;

    /** 起算规则：FROM_PREVIOUS_EXPIRE（未到期/宽限期内）或 FROM_RENEWED_AT（超过宽限期） */
    private String baseTimeRule;

    /** 续期后新到期时间（UTC） */
    private LocalDateTime newExpireTime;

    /** 操作人 ID */
    private Long operatorId;

    /** 操作人登录账号 */
    private String operatorUsername;

    /** 续期备注 */
    private String remark;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC），毫秒精度 */
    private LocalDateTime createTime;

    /** 修改时间（UTC），毫秒精度 */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public void setSiteId(Long siteId) {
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

    public Integer getPeriodCount() {
        return periodCount;
    }

    public void setPeriodCount(Integer periodCount) {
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

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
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

    public Long getUpdateUserId() {
        return updateUserId;
    }

    public void setUpdateUserId(Long updateUserId) {
        this.updateUserId = updateUserId;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }
}
