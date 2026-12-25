package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 代运营授权会话响应视图对象（Issue #10 · Q24）。
 */
public class ImpersonationSessionResponse {

    /** 代运营会话 ID */
    private String sessionId;

    /** 实际执行代运营的平台管理员 ID */
    private String adminId;

    /** 实际平台管理员登录账号 */
    private String adminUsername;

    /** 实际平台管理员显示名称 */
    private String adminDisplayName;

    /** 目标工作空间 ID */
    private String targetWorkspaceId;

    /** 目标外贸企业名称 */
    private String targetEnterpriseName;

    /** 登记的代运营原因 */
    private String reason;

    /** 是否具备询盘等隐私数据访问授权 */
    private boolean allowPrivacyAccess;

    /** 会话状态：ACTIVE、ENDED */
    private String status;

    /** 开始时间（UTC） */
    private LocalDateTime startedAt;

    /** 到期时间（UTC） */
    private LocalDateTime expiresAt;

    /** 结束时间（UTC），生效中为空 */
    private LocalDateTime endedAt;

    /** 仅创建会话时返回的短时效代运营访问令牌，列表查询为空 */
    private String accessToken;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getAdminId() {
        return adminId;
    }

    public void setAdminId(String adminId) {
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

    public String getTargetWorkspaceId() {
        return targetWorkspaceId;
    }

    public void setTargetWorkspaceId(String targetWorkspaceId) {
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

    public boolean isAllowPrivacyAccess() {
        return allowPrivacyAccess;
    }

    public void setAllowPrivacyAccess(boolean allowPrivacyAccess) {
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

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }
}
