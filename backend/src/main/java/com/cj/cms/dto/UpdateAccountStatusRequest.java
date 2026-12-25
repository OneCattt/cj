package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员启用或停用外贸企业账号请求参数（Issue #9 · Q23）。
 * 停用账号仅禁止客户登录，不连带改变站点对外服务状态。
 */
public class UpdateAccountStatusRequest {

    /** 目标账号状态，枚举值：ACTIVE（启用）、DISABLED（停用），非空 */
    @NotBlank(message = "请指定目标状态")
    @Pattern(regexp = "ACTIVE|DISABLED", message = "状态仅支持 ACTIVE 或 DISABLED")
    private String status;

    /** 操作原因说明，可选 */
    @Size(max = 255, message = "操作原因长度不能超过 255 个字符")
    private String reason;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
