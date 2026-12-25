package com.cj.cms.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 平台管理员调整工作空间资源额度请求参数（Issue #8 · Q25、Q53、Q55）。
 * 调低额度保留既有站点与数据，仅阻止超额新建。
 */
public class UpdateWorkspaceQuotasRequest {

    /** 最大站点数（1~1000），为空时保持原值 */
    @Min(value = 1, message = "最大站点数不能少于 1")
    @Max(value = 1000, message = "最大站点数不能超过 1000")
    private Integer maxSites;

    /** 共享存储上限（字节），为空时保持原值 */
    @Min(value = 1048576, message = "共享存储上限不能小于 1 MB")
    private Long maxStorageBytes;

    /** 单站最大域名数（1~50），为空时保持原值 */
    @Min(value = 1, message = "单站最大域名数不能少于 1")
    @Max(value = 50, message = "单站最大域名数不能超过 50")
    private Integer maxDomainsPerSite;

    /** 单站最大启用语言数（1~30），为空时保持原值 */
    @Min(value = 1, message = "单站最大语言数不能少于 1")
    @Max(value = 30, message = "单站最大语言数不能超过 30")
    private Integer maxLanguagesPerSite;

    /** 调整原因说明，可选 */
    @Size(max = 255, message = "调整原因长度不能超过 255 个字符")
    private String reason;

    public Integer getMaxSites() {
        return maxSites;
    }

    public void setMaxSites(Integer maxSites) {
        this.maxSites = maxSites;
    }

    public Long getMaxStorageBytes() {
        return maxStorageBytes;
    }

    public void setMaxStorageBytes(Long maxStorageBytes) {
        this.maxStorageBytes = maxStorageBytes;
    }

    public Integer getMaxDomainsPerSite() {
        return maxDomainsPerSite;
    }

    public void setMaxDomainsPerSite(Integer maxDomainsPerSite) {
        this.maxDomainsPerSite = maxDomainsPerSite;
    }

    public Integer getMaxLanguagesPerSite() {
        return maxLanguagesPerSite;
    }

    public void setMaxLanguagesPerSite(Integer maxLanguagesPerSite) {
        this.maxLanguagesPerSite = maxLanguagesPerSite;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
