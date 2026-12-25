package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 平台系统操作与代运营审计日志分页响应（Issues #9、#10 · Q22、Q23、Q24）。
 */
public class AuditLogPageResponse {

    /** 当前页码（从 1 开始） */
    private int page;

    /** 每页条数 */
    private int pageSize;

    /** 符合筛选条件的总条数 */
    private long total;

    /** 当前页审计日志列表 */
    private List<AuditLogItem> items;

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public List<AuditLogItem> getItems() {
        return items;
    }

    public void setItems(List<AuditLogItem> items) {
        this.items = items;
    }

    /**
     * 单条审计日志条目。
     */
    public static class AuditLogItem {

        /** 审计日志主键 ID */
        private String id;

        /** 实际操作人类型：PLATFORM_ADMIN、ENTERPRISE_USER、SYSTEM */
        private String operatorType;

        /** 实际操作人 ID */
        private String operatorId;

        /** 实际操作人登录账号 */
        private String operatorUsername;

        /** 实际操作人显示名称 */
        private String operatorDisplayName;

        /** 若为代运营操作，关联的代运营会话 ID */
        private String impersonationSessionId;

        /** 操作动作编码 */
        private String action;

        /** 目标工作空间 ID */
        private String targetWorkspaceId;

        /** 目标站点 ID */
        private String targetSiteId;

        /** 目标资源类型 */
        private String targetType;

        /** 目标资源 ID */
        private String targetId;

        /** 登记的操作或代运营原因 */
        private String reason;

        /** 结构化变更详情 JSON */
        private String detailJson;

        /** 操作时间（UTC） */
        private LocalDateTime createTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getOperatorType() {
            return operatorType;
        }

        public void setOperatorType(String operatorType) {
            this.operatorType = operatorType;
        }

        public String getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(String operatorId) {
            this.operatorId = operatorId;
        }

        public String getOperatorUsername() {
            return operatorUsername;
        }

        public void setOperatorUsername(String operatorUsername) {
            this.operatorUsername = operatorUsername;
        }

        public String getOperatorDisplayName() {
            return operatorDisplayName;
        }

        public void setOperatorDisplayName(String operatorDisplayName) {
            this.operatorDisplayName = operatorDisplayName;
        }

        public String getImpersonationSessionId() {
            return impersonationSessionId;
        }

        public void setImpersonationSessionId(String impersonationSessionId) {
            this.impersonationSessionId = impersonationSessionId;
        }

        public String getAction() {
            return action;
        }

        public void setAction(String action) {
            this.action = action;
        }

        public String getTargetWorkspaceId() {
            return targetWorkspaceId;
        }

        public void setTargetWorkspaceId(String targetWorkspaceId) {
            this.targetWorkspaceId = targetWorkspaceId;
        }

        public String getTargetSiteId() {
            return targetSiteId;
        }

        public void setTargetSiteId(String targetSiteId) {
            this.targetSiteId = targetSiteId;
        }

        public String getTargetType() {
            return targetType;
        }

        public void setTargetType(String targetType) {
            this.targetType = targetType;
        }

        public String getTargetId() {
            return targetId;
        }

        public void setTargetId(String targetId) {
            this.targetId = targetId;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }

        public String getDetailJson() {
            return detailJson;
        }

        public void setDetailJson(String detailJson) {
            this.detailJson = detailJson;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }
    }
}
