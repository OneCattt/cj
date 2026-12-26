package com.cj.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员为工作空间充值或调整 AI 积分的请求参数（Issue #51 · Q13、Q22）。
 */
public class AdjustWorkspaceCreditsRequest {

    /** 变动类型：ADMIN_RECHARGE（充值，正数）或 ADMIN_ADJUST（调整，正负均可），非空 */
    @NotBlank(message = "请指定积分变动类型")
    private String changeType;

    /** 变动积分数（单位：积分），充值必须 > 0，调整不可为 0 */
    @NotNull(message = "请输入变动积分数")
    private Long deltaCredits;

    /** 幂等请求键（重复操作不重复入账），非空 */
    @NotBlank(message = "请提供幂等请求键")
    @Size(max = 128, message = "幂等请求键不能超过 128 个字符")
    private String requestKey;

    /** 调整说明或对账备注，非空 */
    @NotBlank(message = "请填写调整说明")
    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;

    public String getChangeType() { return changeType; }
    public void setChangeType(String changeType) { this.changeType = changeType; }
    public Long getDeltaCredits() { return deltaCredits; }
    public void setDeltaCredits(Long deltaCredits) { this.deltaCredits = deltaCredits; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
