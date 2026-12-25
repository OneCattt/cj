package com.cj.cms.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员手动续期站点请求参数（Issue #12 · Q29、Q56）。
 * 通过 {@code requestKey} 保证重复提交同一续期请求只延长一次。
 */
public class RenewSiteRequest {

    /** 续期幂等请求键，非空，长度 1~128 */
    @NotBlank(message = "缺少续期幂等请求键")
    @Size(max = 128, message = "幂等请求键长度不能超过 128 个字符")
    private String requestKey;

    /** 续期周期单位，枚举值：MONTH（按月）、YEAR（按年），非空 */
    @NotBlank(message = "请选择续期周期单位")
    @Pattern(regexp = "MONTH|YEAR", message = "续期周期仅支持 MONTH 或 YEAR")
    private String periodUnit;

    /** 续期周期数量，1~120 */
    @Min(value = 1, message = "续期数量至少为 1")
    @Max(value = 120, message = "续期数量不能超过 120")
    private int periodCount = 1;

    /** 续期备注，可选 */
    @Size(max = 255, message = "备注长度不能超过 255 个字符")
    private String remark;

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

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
