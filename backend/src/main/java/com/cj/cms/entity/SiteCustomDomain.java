package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点自定义域名与 HTTPS 证书状态实体，对应表 {@code site_custom_domain}（Issue #63 · Q25、Q49、Q51、Q53、Q58）。
 */
@TableName("site_custom_domain")
public class SiteCustomDomain {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 所属站点 ID */
    private Long siteId;
    /** 规范化后的自定义域名 */
    private String domainName;
    /** 归属验证 TXT 令牌 */
    private String verificationToken;
    /** 归属是否已验证：0 否，1 是 */
    private Integer ownershipVerified;
    /** DNS 状态：PENDING、VERIFIED */
    private String dnsStatus;
    /** HTTPS 证书状态：PENDING、ACTIVE、REVOKED */
    private String sslStatus;
    /** 是否主域名：0 否，1 是 */
    private Integer isPrimary;
    /** 非主域是否 301 跳转主域：0 否，1 是 */
    private Integer redirectToPrimary;
    /** 验证通过时间（UTC） */
    private LocalDateTime verifiedTime;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getDomainName() { return domainName; }
    public void setDomainName(String domainName) { this.domainName = domainName; }
    public String getVerificationToken() { return verificationToken; }
    public void setVerificationToken(String verificationToken) { this.verificationToken = verificationToken; }
    public Integer getOwnershipVerified() { return ownershipVerified; }
    public void setOwnershipVerified(Integer ownershipVerified) { this.ownershipVerified = ownershipVerified; }
    public String getDnsStatus() { return dnsStatus; }
    public void setDnsStatus(String dnsStatus) { this.dnsStatus = dnsStatus; }
    public String getSslStatus() { return sslStatus; }
    public void setSslStatus(String sslStatus) { this.sslStatus = sslStatus; }
    public Integer getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Integer isPrimary) { this.isPrimary = isPrimary; }
    public Integer getRedirectToPrimary() { return redirectToPrimary; }
    public void setRedirectToPrimary(Integer redirectToPrimary) { this.redirectToPrimary = redirectToPrimary; }
    public LocalDateTime getVerifiedTime() { return verifiedTime; }
    public void setVerifiedTime(LocalDateTime verifiedTime) { this.verifiedTime = verifiedTime; }
    public Long getUpdateUserId() { return updateUserId; }
    public void setUpdateUserId(Long updateUserId) { this.updateUserId = updateUserId; }
    public Long getCreateUserId() { return createUserId; }
    public void setCreateUserId(Long createUserId) { this.createUserId = createUserId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
}
