package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员发起有审计代运营会话请求参数（Issue #10 · Q24）。
 * 必须登记原因；询盘等隐私权限默认不授予，且切换企业不沿用上一次授权。
 */
public class StartImpersonationRequest {

    /** 目标外贸企业工作空间 ID，非空 */
    @NotNull(message = "请选择目标企业工作空间")
    private Long workspaceId;

    /** 代运营原因登记，必填，长度 2~255 */
    @NotBlank(message = "进入代运营前必须登记原因")
    @Size(min = 2, max = 255, message = "代运营原因长度需在 2~255 个字符之间")
    private String reason;

    /** 是否单独授予询盘等隐私数据访问权限，默认 false */
    private boolean allowPrivacyAccess;

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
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
}
