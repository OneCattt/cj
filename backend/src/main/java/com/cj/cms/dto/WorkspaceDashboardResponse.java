package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客户工作台概览响应，仅返回当前已认证外贸企业所属工作空间的数据（Q48）。
 */
public class WorkspaceDashboardResponse {

    /** 工作空间 ID（字符串格式），非空 */
    private String workspaceId;

    /** 工作空间唯一编码，非空 */
    private String workspaceCode;

    /** 外贸企业名称，非空 */
    private String enterpriseName;

    /** 当前登录账号，非空 */
    private String username;

    /** 当前账号显示名称，非空 */
    private String displayName;

    /** 当前站点数量，单位：个 */
    private int siteCount;

    /** 最大站点数，单位：个 */
    private int maxSites;

    /** 已用共享存储，单位：字节 */
    private long usedStorageBytes;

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

    /** 名下站点列表，空工作台返回空数组 */
    private List<SiteSummaryResponse> sites;

    /** 最近积分流水，按时间倒序 */
    private List<CreditLedgerItem> recentCreditLedgers;

    /** 代运营上下文信息，普通客户账号登录时为空（Q24） */
    private ImpersonationContext impersonation;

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

    public long getUsedStorageBytes() {
        return usedStorageBytes;
    }

    public void setUsedStorageBytes(long usedStorageBytes) {
        this.usedStorageBytes = usedStorageBytes;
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

    public List<SiteSummaryResponse> getSites() {
        return sites;
    }

    public void setSites(List<SiteSummaryResponse> sites) {
        this.sites = sites;
    }

    public List<CreditLedgerItem> getRecentCreditLedgers() {
        return recentCreditLedgers;
    }

    public void setRecentCreditLedgers(List<CreditLedgerItem> recentCreditLedgers) {
        this.recentCreditLedgers = recentCreditLedgers;
    }

    public ImpersonationContext getImpersonation() {
        return impersonation;
    }

    public void setImpersonation(ImpersonationContext impersonation) {
        this.impersonation = impersonation;
    }

    /**
     * 当前代运营会话上下文摘要（用于工作台醒目展示操作人、原因与隐私权限）。
     */
    public static class ImpersonationContext {
        /** 代运营会话 ID */
        private String sessionId;

        /** 实际执行代运营的平台管理员账号 */
        private String adminUsername;

        /** 实际平台管理员显示名称 */
        private String adminDisplayName;

        /** 登记的代运营原因 */
        private String reason;

        /** 是否具备询盘等隐私数据访问权限 */
        private boolean allowPrivacyAccess;

        public String getSessionId() {
            return sessionId;
        }

        public void setSessionId(String sessionId) {
            this.sessionId = sessionId;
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

    /**
     * AI 积分流水简要项。
     */
    public static class CreditLedgerItem {
        /** 流水 ID（字符串格式），非空 */
        private String id;

        /** 变动类型，枚举值：INITIAL_GRANT、ADMIN_RECHARGE、ADMIN_ADJUST、RESERVE、SETTLE、RELEASE */
        private String changeType;

        /** 变动积分数，单位：积分 */
        private long deltaCredits;

        /** 变动后可用积分，单位：积分 */
        private long balanceAfter;

        /** 变动说明，可为空 */
        private String remark;

        /** 创建时间（UTC） */
        private LocalDateTime createTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getChangeType() {
            return changeType;
        }

        public void setChangeType(String changeType) {
            this.changeType = changeType;
        }

        public long getDeltaCredits() {
            return deltaCredits;
        }

        public void setDeltaCredits(long deltaCredits) {
            this.deltaCredits = deltaCredits;
        }

        public long getBalanceAfter() {
            return balanceAfter;
        }

        public void setBalanceAfter(long balanceAfter) {
            this.balanceAfter = balanceAfter;
        }

        public String getRemark() {
            return remark;
        }

        public void setRemark(String remark) {
            this.remark = remark;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }
    }
}
