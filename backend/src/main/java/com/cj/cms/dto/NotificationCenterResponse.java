package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客户工作台通知中心响应，包含站内通知列表与邮件投递/失败补发记录（Issue #7 · Q57）。
 */
public class NotificationCenterResponse {

    /** 未读站内通知数量 */
    private long unreadCount;

    /** 发送失败待补发的邮件任务数量 */
    private long failedEmailCount;

    /** 站内通知列表（按时间倒序） */
    private List<NotificationItem> notifications;

    /** 邮件投递与重试任务列表（按时间倒序） */
    private List<EmailDeliveryItem> emailDeliveries;

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public long getFailedEmailCount() {
        return failedEmailCount;
    }

    public void setFailedEmailCount(long failedEmailCount) {
        this.failedEmailCount = failedEmailCount;
    }

    public List<NotificationItem> getNotifications() {
        return notifications;
    }

    public void setNotifications(List<NotificationItem> notifications) {
        this.notifications = notifications;
    }

    public List<EmailDeliveryItem> getEmailDeliveries() {
        return emailDeliveries;
    }

    public void setEmailDeliveries(List<EmailDeliveryItem> emailDeliveries) {
        this.emailDeliveries = emailDeliveries;
    }

    /**
     * 站内通知条目，可按 {@code sourceType} 与 {@code sourceId} 追溯原始业务记录（如询盘）。
     */
    public static class NotificationItem {

        /** 通知 ID（字符串格式） */
        private String id;

        /** 所属站点 ID（字符串格式），可空 */
        private String siteId;

        /** 事件类型，如 INQUIRY_RECEIVED */
        private String eventType;

        /** 来源业务类型，如 INQUIRY */
        private String sourceType;

        /** 来源业务 ID（如询盘 ID，字符串格式） */
        private String sourceId;

        /** 通知标题 */
        private String title;

        /** 通知摘要正文 */
        private String content;

        /** 是否已读 */
        private boolean read;

        /** 已读时间（UTC） */
        private LocalDateTime readTime;

        /** 创建时间（UTC） */
        private LocalDateTime createTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getSiteId() {
            return siteId;
        }

        public void setSiteId(String siteId) {
            this.siteId = siteId;
        }

        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        public String getSourceType() {
            return sourceType;
        }

        public void setSourceType(String sourceType) {
            this.sourceType = sourceType;
        }

        public String getSourceId() {
            return sourceId;
        }

        public void setSourceId(String sourceId) {
            this.sourceId = sourceId;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public boolean isRead() {
            return read;
        }

        public void setRead(boolean read) {
            this.read = read;
        }

        public LocalDateTime getReadTime() {
            return readTime;
        }

        public void setReadTime(LocalDateTime readTime) {
            this.readTime = readTime;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }
    }

    /**
     * 邮件投递任务与诊断记录条目，支持失败后人工一键补发。
     */
    public static class EmailDeliveryItem {

        /** 邮件任务 ID（字符串格式） */
        private String id;

        /** 所属站点 ID（字符串格式），可空 */
        private String siteId;

        /** 事件类型，如 INQUIRY_RECEIVED */
        private String eventType;

        /** 来源业务类型，如 INQUIRY */
        private String sourceType;

        /** 来源业务 ID（如询盘 ID，字符串格式） */
        private String sourceId;

        /** 收件人邮箱 */
        private String recipientEmail;

        /** 邮件主题 */
        private String subject;

        /** 投递状态：PENDING、SENT、FAILED */
        private String status;

        /** 尝试发送次数 */
        private int attemptCount;

        /** 最近失败异常类型 */
        private String lastErrorType;

        /** 最近失败原因 */
        private String lastErrorMessage;

        /** 最近一次发送耗时（毫秒） */
        private long lastDurationMs;

        /** 最近尝试时间（UTC） */
        private LocalDateTime lastAttemptTime;

        /** 成功发送时间（UTC） */
        private LocalDateTime sentTime;

        /** 创建时间（UTC） */
        private LocalDateTime createTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getSiteId() {
            return siteId;
        }

        public void setSiteId(String siteId) {
            this.siteId = siteId;
        }

        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        public String getSourceType() {
            return sourceType;
        }

        public void setSourceType(String sourceType) {
            this.sourceType = sourceType;
        }

        public String getSourceId() {
            return sourceId;
        }

        public void setSourceId(String sourceId) {
            this.sourceId = sourceId;
        }

        public String getRecipientEmail() {
            return recipientEmail;
        }

        public void setRecipientEmail(String recipientEmail) {
            this.recipientEmail = recipientEmail;
        }

        public String getSubject() {
            return subject;
        }

        public void setSubject(String subject) {
            this.subject = subject;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public int getAttemptCount() {
            return attemptCount;
        }

        public void setAttemptCount(int attemptCount) {
            this.attemptCount = attemptCount;
        }

        public String getLastErrorType() {
            return lastErrorType;
        }

        public void setLastErrorType(String lastErrorType) {
            this.lastErrorType = lastErrorType;
        }

        public String getLastErrorMessage() {
            return lastErrorMessage;
        }

        public void setLastErrorMessage(String lastErrorMessage) {
            this.lastErrorMessage = lastErrorMessage;
        }

        public long getLastDurationMs() {
            return lastDurationMs;
        }

        public void setLastDurationMs(long lastDurationMs) {
            this.lastDurationMs = lastDurationMs;
        }

        public LocalDateTime getLastAttemptTime() {
            return lastAttemptTime;
        }

        public void setLastAttemptTime(LocalDateTime lastAttemptTime) {
            this.lastAttemptTime = lastAttemptTime;
        }

        public LocalDateTime getSentTime() {
            return sentTime;
        }

        public void setSentTime(LocalDateTime sentTime) {
            this.sentTime = sentTime;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }
    }
}
