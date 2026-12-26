package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作空间共享积分余额与分页对账流水视图对象（Issue #51 · Q13、Q60）。
 */
public class CreditLedgerPageResponse {

    /** 工作空间 ID */
    private String workspaceId;
    /** 当前可用积分余额 */
    private long aiCreditBalance;
    /** 当前预占中积分 */
    private long aiCreditReserved;
    /** 当前页码（从 1 开始） */
    private int page;
    /** 每页条数 */
    private int pageSize;
    /** 总流水条数 */
    private long total;
    /** 流水明细列表 */
    private List<LedgerItem> items;

    /** 单条积分对账流水 */
    public static class LedgerItem {
        private String id;
        private String changeType;
        private long deltaCredits;
        private long balanceBefore;
        private long balanceAfter;
        private String idempotencyKey;
        private String operatorType;
        private String operatorId;
        private String siteId;
        private String taskId;
        private String remark;
        private boolean newlyCreated;
        private LocalDateTime createTime;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getChangeType() { return changeType; }
        public void setChangeType(String changeType) { this.changeType = changeType; }
        public long getDeltaCredits() { return deltaCredits; }
        public void setDeltaCredits(long deltaCredits) { this.deltaCredits = deltaCredits; }
        public long getBalanceBefore() { return balanceBefore; }
        public void setBalanceBefore(long balanceBefore) { this.balanceBefore = balanceBefore; }
        public long getBalanceAfter() { return balanceAfter; }
        public void setBalanceAfter(long balanceAfter) { this.balanceAfter = balanceAfter; }
        public String getIdempotencyKey() { return idempotencyKey; }
        public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
        public String getOperatorType() { return operatorType; }
        public void setOperatorType(String operatorType) { this.operatorType = operatorType; }
        public String getOperatorId() { return operatorId; }
        public void setOperatorId(String operatorId) { this.operatorId = operatorId; }
        public String getSiteId() { return siteId; }
        public void setSiteId(String siteId) { this.siteId = siteId; }
        public String getTaskId() { return taskId; }
        public void setTaskId(String taskId) { this.taskId = taskId; }
        public String getRemark() { return remark; }
        public void setRemark(String remark) { this.remark = remark; }
        public boolean isNewlyCreated() { return newlyCreated; }
        public void setNewlyCreated(boolean newlyCreated) { this.newlyCreated = newlyCreated; }
        public LocalDateTime getCreateTime() { return createTime; }
        public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    }

    public String getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(String workspaceId) { this.workspaceId = workspaceId; }
    public long getAiCreditBalance() { return aiCreditBalance; }
    public void setAiCreditBalance(long aiCreditBalance) { this.aiCreditBalance = aiCreditBalance; }
    public long getAiCreditReserved() { return aiCreditReserved; }
    public void setAiCreditReserved(long aiCreditReserved) { this.aiCreditReserved = aiCreditReserved; }
    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }
    public int getPageSize() { return pageSize; }
    public void setPageSize(int pageSize) { this.pageSize = pageSize; }
    public long getTotal() { return total; }
    public void setTotal(long total) { this.total = total; }
    public List<LedgerItem> getItems() { return items; }
    public void setItems(List<LedgerItem> items) { this.items = items; }
}
