package com.cj.cms.dto;

import jakarta.validation.constraints.Size;

/**
 * 平台管理员手工停服或恢复站点服务请求参数（Issue #11 · Q23、ADR-0004）。
 */
public class ManualSuspendRequest {

    /** 操作原因说明，可选 */
    @Size(max = 255, message = "原因长度不能超过 255 个字符")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
