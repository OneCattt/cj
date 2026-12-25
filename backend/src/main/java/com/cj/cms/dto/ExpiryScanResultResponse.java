package com.cj.cms.dto;

/**
 * 站点到期提醒与超宽限期停服巡检执行结果（Issue #12 · Q29）。
 */
public class ExpiryScanResultResponse {

    /** 本次巡检检查的站点总数 */
    private int checkedSites;

    /** 触发提前 30 天提醒的站点数 */
    private int reminded30dCount;

    /** 触发提前 7 天强提醒的站点数 */
    private int reminded7dCount;

    /** 超过 7 天宽限期新执行自动停服的站点数 */
    private int expiredSuspendedCount;

    public int getCheckedSites() {
        return checkedSites;
    }

    public void setCheckedSites(int checkedSites) {
        this.checkedSites = checkedSites;
    }

    public int getReminded30dCount() {
        return reminded30dCount;
    }

    public void setReminded30dCount(int reminded30dCount) {
        this.reminded30dCount = reminded30dCount;
    }

    public int getReminded7dCount() {
        return reminded7dCount;
    }

    public void setReminded7dCount(int reminded7dCount) {
        this.reminded7dCount = reminded7dCount;
    }

    public int getExpiredSuspendedCount() {
        return expiredSuspendedCount;
    }

    public void setExpiredSuspendedCount(int expiredSuspendedCount) {
        this.expiredSuspendedCount = expiredSuspendedCount;
    }
}
