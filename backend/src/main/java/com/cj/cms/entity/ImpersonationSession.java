package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 平台人员代运营授权会话实体，对应表 {@code impersonation_session}（Issue #10 · Q24）。
 * 强绑定单一目标工作空间与独立隐私权限标志，切换企业时旧会话立即失效、绝不继承授权。
 */
@TableName("impersonation_session")
public class ImpersonationSession {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 实际执行代运营的平台管理员 ID，非空 */
    private Long adminId;

    /** 实际平台管理员登录账号，非空 */
    private String adminUsername;

    /** 实际平台管理员显示名称，非空 */
    private String adminDisplayName;

    /** 目标外贸企业工作空间 ID，非空 */
    private Long targetWorkspaceId;

    /** 目标外贸企业名称快照，非空 */
    private String targetEnterpriseName;

    /** 登记的代运营原因，非空 */
    private String reason;

    /** 是否单独授权访问询盘等隐私数据，0：否（默认），1：是 */
    private Integer allowPrivacyAccess;

    /** 会话状态，枚举值：ACTIVE（生效中）、ENDED（已结束） */
    private String status;

    /** 会话开始时间（UTC） */
    private LocalDateTime startedAt;

    /** 会话到期时间（UTC） */
    private LocalDateTime expiresAt;

    /** 会话结束时间（UTC），生效中为空 */
    private LocalDateTime endedAt;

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

    public Long getAdminId() {
        return adminId;
    }

    public void setAdminId(Long adminId) {
        this.adminId = adminId;
    }

    public String getAdminUsername() {
        return adminUsername;
    }

    public void setAdminUsername(String adminUsername) {
        this.adminUsername = adminUsername;
    }

    public String getAdminDisplayName() {
        return adminDisplayName;
    }

    public void setAdminDisplayName(String adminDisplayName) {
        this.adminDisplayName = adminDisplayName;
    }

    public Long getTargetWorkspaceId() {
        return targetWorkspaceId;
    }

    public void setTargetWorkspaceId(Long targetWorkspaceId) {
        this.targetWorkspaceId = targetWorkspaceId;
    }

    public String getTargetEnterpriseName() {
        return targetEnterpriseName;
    }

    public void setTargetEnterpriseName(String targetEnterpriseName) {
        this.targetEnterpriseName = targetEnterpriseName;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Integer getAllowPrivacyAccess() {
        return allowPrivacyAccess;
    }

    public void setAllowPrivacyAccess(Integer allowPrivacyAccess) {
        this.allowPrivacyAccess = allowPrivacyAccess;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(LocalDateTime endedAt) {
        this.endedAt = endedAt;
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
