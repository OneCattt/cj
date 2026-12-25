package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 平台开户结果与外贸企业工作空间摘要视图对象。
 */
public class EnterpriseOnboardingResponse {

    /** 外贸企业账号 ID（字符串格式），非空 */
    private String accountId;

    /** 所属工作空间 ID（字符串格式），非空 */
    private String workspaceId;

    /** 工作空间唯一编码，非空 */
    private String workspaceCode;

    /** 外贸企业名称，非空 */
    private String enterpriseName;

    /** 登录账号，非空 */
    private String username;

    /** 账号显示名称，非空 */
    private String displayName;

    /** 账号状态，枚举值：ACTIVE（启用）、DISABLED（停用） */
    private String accountStatus;

    /** 当前已建站点数，单位：个 */
    private int siteCount;

    /** 最大站点数，单位：个 */
    private int maxSites;

    /** 共享存储上限，单位：字节 */
    private long maxStorageBytes;

    /** 单站最大域名数，单位：个 */
    private int maxDomainsPerSite;

    /** 单站可启用语言数（含默认语言），单位：种 */
    private int maxLanguagesPerSite;

    /** 可用 AI 积分余额，单位：积分 */
    private long aiCreditBalance;

    /** 预占中的 AI 积分，单位：积分 */
    private long aiCreditReserved;

    /** 是否为本次新创建的账号；false 表示命中幂等防重返回已有记录 */
    private boolean newlyCreated;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    public String getAccountId() {
        return accountId;
    }

    public void setAccountId(String accountId) {
        this.accountId = accountId;
    }

    public String getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getWorkspaceCode() {
        return workspaceCode;
    }

    public void setWorkspaceCode(String workspaceCode) {
        this.workspaceCode = workspaceCode;
    }

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public void setAccountStatus(String accountStatus) {
        this.accountStatus = accountStatus;
    }

    public int getSiteCount() {
        return siteCount;
    }

    public void setSiteCount(int siteCount) {
        this.siteCount = siteCount;
    }

    public int getMaxSites() {
        return maxSites;
    }

    public void setMaxSites(int maxSites) {
        this.maxSites = maxSites;
    }

    public long getMaxStorageBytes() {
        return maxStorageBytes;
    }

    public void setMaxStorageBytes(long maxStorageBytes) {
        this.maxStorageBytes = maxStorageBytes;
    }

    public int getMaxDomainsPerSite() {
        return maxDomainsPerSite;
    }

    public void setMaxDomainsPerSite(int maxDomainsPerSite) {
        this.maxDomainsPerSite = maxDomainsPerSite;
    }

    public int getMaxLanguagesPerSite() {
        return maxLanguagesPerSite;
    }

    public void setMaxLanguagesPerSite(int maxLanguagesPerSite) {
        this.maxLanguagesPerSite = maxLanguagesPerSite;
    }

    public long getAiCreditBalance() {
        return aiCreditBalance;
    }

    public void setAiCreditBalance(long aiCreditBalance) {
        this.aiCreditBalance = aiCreditBalance;
    }

    public long getAiCreditReserved() {
        return aiCreditReserved;
    }

    public void setAiCreditReserved(long aiCreditReserved) {
        this.aiCreditReserved = aiCreditReserved;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
