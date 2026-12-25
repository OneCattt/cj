package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.NotificationCenterResponse;
import com.cj.cms.entity.EmailDeliveryTask;
import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.entity.WorkspaceNotification;
import com.cj.cms.mapper.EmailDeliveryTaskMapper;
import com.cj.cms.mapper.EnterpriseAccountMapper;
import com.cj.cms.mapper.WorkspaceNotificationMapper;
import com.cj.cms.security.AuthPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 询盘双渠道提醒服务（站内通知 + 邮件投递与故障补发，Issue #7 · Q57）。
 * 邮件通道故障时仅记录可重试失败任务，绝不回滚询盘主业务，也不向买家提示失败。
 */
@Service
public class WorkspaceNotificationService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceNotificationService.class);
    private static final String EVENT_INQUIRY_RECEIVED = "INQUIRY_RECEIVED";
    private static final String SOURCE_INQUIRY = "INQUIRY";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_FAILED = "FAILED";

    private final WorkspaceNotificationMapper notificationMapper;
    private final EmailDeliveryTaskMapper emailDeliveryTaskMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;
    private final EmailDeliveryGateway emailDeliveryGateway;
    private final TransactionTemplate transactionTemplate;

    public WorkspaceNotificationService(
            WorkspaceNotificationMapper notificationMapper,
            EmailDeliveryTaskMapper emailDeliveryTaskMapper,
            EnterpriseAccountMapper enterpriseAccountMapper,
            EmailDeliveryGateway emailDeliveryGateway,
            TransactionTemplate transactionTemplate
    ) {
        this.notificationMapper = notificationMapper;
        this.emailDeliveryTaskMapper = emailDeliveryTaskMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
        this.emailDeliveryGateway = emailDeliveryGateway;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 为新入库询盘派发站内通知与邮件提醒。
     * 本方法在询盘提交事务外执行：任何邮件故障都被捕获并持久化为 FAILED 任务，绝不抛出打断买家提交。
     */
    public void dispatchInquiryNotification(SiteInquiry inquiry) {
        String eventKey = SOURCE_INQUIRY + ":" + inquiry.getId();
        String recipientEmail = resolveWorkspaceRecipientEmail(inquiry.getWorkspaceId());

        String productLabel = (inquiry.getProductNameSnapshot() != null && !inquiry.getProductNameSnapshot().isBlank())
                ? inquiry.getProductNameSnapshot()
                : "站点表单";
        String title = "新询盘：" + inquiry.getBuyerName() + " 咨询「" + productLabel + "」";
        String content = "站点：" + inquiry.getSiteNameSnapshot()
                + " | 买家：" + inquiry.getBuyerName() + " (" + inquiry.getBuyerEmail() + ")"
                + " | 留言：" + truncate(inquiry.getMessage(), 160);

        String emailSubject = "[" + inquiry.getSiteNameSnapshot() + "] 新买家询盘 - " + productLabel;
        String emailBody = buildInquiryEmailBody(inquiry, productLabel);

        EmailDeliveryTask task = createRecordsIdempotently(
                inquiry, eventKey, title, content, recipientEmail, emailSubject, emailBody
        );

        if (task != null && !STATUS_SENT.equals(task.getStatus())) {
            attemptEmailSend(task, 0L);
        }
    }

    /**
     * 派发通用业务双渠道提醒（站点到期提醒、超宽限期停服等，幂等键防重复通知，Q29、Q57）。
     */
    public void dispatchBusinessNotification(
            Long workspaceId,
            Long siteId,
            String eventType,
            String eventKey,
            String sourceType,
            Long sourceId,
            String title,
            String content,
            String emailSubject,
            String emailBody
    ) {
        String recipientEmail = resolveWorkspaceRecipientEmail(workspaceId);
        EmailDeliveryTask task = createGenericRecordsIdempotently(
                workspaceId, siteId, eventType, eventKey, sourceType, sourceId,
                title, content, recipientEmail, emailSubject, emailBody
        );
        if (task != null && !STATUS_SENT.equals(task.getStatus())) {
            attemptEmailSend(task, 0L);
        }
    }

    /**
     * 查询当前工作空间的通知中心（站内通知 + 邮件投递状态/失败补发记录）。
     */
    public NotificationCenterResponse getNotificationCenter(AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (!principal.canAccessPrivacyData()) {
            throw BusinessException.forbidden("当前代运营会话未获得询盘及提醒隐私数据访问授权");
        }

        List<WorkspaceNotification> notifications = notificationMapper.selectList(
                new LambdaQueryWrapper<WorkspaceNotification>()
                        .eq(WorkspaceNotification::getWorkspaceId, workspaceId)
                        .orderByDesc(WorkspaceNotification::getCreateTime)
                        .orderByDesc(WorkspaceNotification::getId)
                        .last("LIMIT 50")
        );
        Long unreadCount = notificationMapper.selectCount(
                new LambdaQueryWrapper<WorkspaceNotification>()
                        .eq(WorkspaceNotification::getWorkspaceId, workspaceId)
                        .eq(WorkspaceNotification::getIsRead, 0)
        );

        List<EmailDeliveryTask> tasks = emailDeliveryTaskMapper.selectList(
                new LambdaQueryWrapper<EmailDeliveryTask>()
                        .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                        .orderByDesc(EmailDeliveryTask::getCreateTime)
                        .orderByDesc(EmailDeliveryTask::getId)
                        .last("LIMIT 50")
        );
        Long failedCount = emailDeliveryTaskMapper.selectCount(
                new LambdaQueryWrapper<EmailDeliveryTask>()
                        .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                        .eq(EmailDeliveryTask::getStatus, STATUS_FAILED)
        );

        NotificationCenterResponse resp = new NotificationCenterResponse();
        resp.setUnreadCount(unreadCount == null ? 0L : unreadCount);
        resp.setFailedEmailCount(failedCount == null ? 0L : failedCount);
        resp.setNotifications(notifications.stream().map(this::toNotificationItem).toList());
        resp.setEmailDeliveries(tasks.stream().map(this::toEmailItem).toList());
        return resp;
    }

    /**
     * 标记站内通知为已读。
     */
    public NotificationCenterResponse.NotificationItem markNotificationRead(Long notificationId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (!principal.canAccessPrivacyData()) {
            throw BusinessException.forbidden("当前代运营会话未获得询盘及提醒隐私数据访问授权");
        }
        WorkspaceNotification notification = notificationMapper.selectOne(
                new LambdaQueryWrapper<WorkspaceNotification>()
                        .eq(WorkspaceNotification::getId, notificationId)
                        .eq(WorkspaceNotification::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (notification == null) {
            throw BusinessException.notFound("站内通知不存在或无权访问");
        }
        if (notification.getIsRead() == null || notification.getIsRead() == 0) {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            notification.setIsRead(1);
            notification.setReadTime(now);
            notification.setUpdateUserId(principal.userId());
            notification.setUpdateTime(now);
            notificationMapper.updateById(notification);
        }
        return toNotificationItem(notification);
    }

    /**
     * 手动补发单条失败或待发送的邮件提醒任务；已发送的任务幂等返回不再重发，绝不重复入库原询盘。
     */
    public NotificationCenterResponse.EmailDeliveryItem retryEmailTask(Long taskId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (!principal.canAccessPrivacyData()) {
            throw BusinessException.forbidden("当前代运营会话未获得询盘及提醒隐私数据访问授权");
        }
        EmailDeliveryTask task = emailDeliveryTaskMapper.selectOne(
                new LambdaQueryWrapper<EmailDeliveryTask>()
                        .eq(EmailDeliveryTask::getId, taskId)
                        .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (task == null) {
            throw BusinessException.notFound("邮件投递记录不存在或无权访问");
        }
        if (STATUS_SENT.equals(task.getStatus())) {
            return toEmailItem(task);
        }
        attemptEmailSend(task, principal.userId());
        EmailDeliveryTask latest = emailDeliveryTaskMapper.selectById(task.getId());
        return toEmailItem(latest != null ? latest : task);
    }

    /**
     * 批量补发当前工作空间全部失败的邮件提醒任务，逐条判定结果。
     */
    public List<NotificationCenterResponse.EmailDeliveryItem> retryAllFailedEmailTasks(AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (!principal.canAccessPrivacyData()) {
            throw BusinessException.forbidden("当前代运营会话未获得询盘及提醒隐私数据访问授权");
        }
        List<EmailDeliveryTask> failedTasks = emailDeliveryTaskMapper.selectList(
                new LambdaQueryWrapper<EmailDeliveryTask>()
                        .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                        .in(EmailDeliveryTask::getStatus, List.of(STATUS_FAILED, STATUS_PENDING))
                        .orderByAsc(EmailDeliveryTask::getId)
        );
        for (EmailDeliveryTask task : failedTasks) {
            attemptEmailSend(task, principal.userId());
        }
        return failedTasks.stream()
                .map(t -> {
                    EmailDeliveryTask latest = emailDeliveryTaskMapper.selectById(t.getId());
                    return toEmailItem(latest != null ? latest : t);
                })
                .toList();
    }

    private EmailDeliveryTask createRecordsIdempotently(
            SiteInquiry inquiry,
            String eventKey,
            String title,
            String content,
            String recipientEmail,
            String emailSubject,
            String emailBody
    ) {
        return createGenericRecordsIdempotently(
                inquiry.getWorkspaceId(),
                inquiry.getSiteId(),
                EVENT_INQUIRY_RECEIVED,
                eventKey,
                SOURCE_INQUIRY,
                inquiry.getId(),
                title,
                content,
                recipientEmail,
                emailSubject,
                emailBody
        );
    }

    private EmailDeliveryTask createGenericRecordsIdempotently(
            Long workspaceId,
            Long siteId,
            String eventType,
            String eventKey,
            String sourceType,
            Long sourceId,
            String title,
            String content,
            String recipientEmail,
            String emailSubject,
            String emailBody
    ) {
        return transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            WorkspaceNotification existingNotif = notificationMapper.selectOne(
                    new LambdaQueryWrapper<WorkspaceNotification>()
                            .eq(WorkspaceNotification::getWorkspaceId, workspaceId)
                            .eq(WorkspaceNotification::getEventKey, eventKey)
                            .last("LIMIT 1")
            );
            if (existingNotif == null) {
                WorkspaceNotification notif = new WorkspaceNotification();
                notif.setWorkspaceId(workspaceId);
                notif.setSiteId(siteId);
                notif.setEventType(eventType);
                notif.setEventKey(eventKey);
                notif.setSourceType(sourceType);
                notif.setSourceId(sourceId);
                notif.setTitle(truncate(title, 200));
                notif.setContent(content);
                notif.setIsRead(0);
                notif.setCreateUserId(0L);
                notif.setUpdateUserId(0L);
                notif.setCreateTime(now);
                notif.setUpdateTime(now);
                notif.setIsDeleted(0);
                try {
                    notificationMapper.insert(notif);
                } catch (DuplicateKeyException ignored) {
                }
            }

            EmailDeliveryTask existingTask = emailDeliveryTaskMapper.selectOne(
                    new LambdaQueryWrapper<EmailDeliveryTask>()
                            .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                            .eq(EmailDeliveryTask::getEventKey, eventKey)
                            .last("LIMIT 1")
            );
            if (existingTask != null) {
                return existingTask;
            }

            EmailDeliveryTask task = new EmailDeliveryTask();
            task.setWorkspaceId(workspaceId);
            task.setSiteId(siteId);
            task.setEventType(eventType);
            task.setEventKey(eventKey);
            task.setSourceType(sourceType);
            task.setSourceId(sourceId);
            task.setRecipientEmail(recipientEmail);
            task.setSubject(truncate(emailSubject, 255));
            task.setBodyText(emailBody);
            task.setStatus(STATUS_PENDING);
            task.setAttemptCount(0);
            task.setLastErrorType("");
            task.setLastErrorMessage("");
            task.setLastDurationMs(0L);
            task.setCreateUserId(0L);
            task.setUpdateUserId(0L);
            task.setCreateTime(now);
            task.setUpdateTime(now);
            task.setIsDeleted(0);
            try {
                emailDeliveryTaskMapper.insert(task);
                return task;
            } catch (DuplicateKeyException ex) {
                return emailDeliveryTaskMapper.selectOne(
                        new LambdaQueryWrapper<EmailDeliveryTask>()
                                .eq(EmailDeliveryTask::getWorkspaceId, workspaceId)
                                .eq(EmailDeliveryTask::getEventKey, eventKey)
                                .last("LIMIT 1")
                );
            }
        });
    }

    private void attemptEmailSend(EmailDeliveryTask task, Long operatorId) {
        long startNanos = System.nanoTime();
        LocalDateTime attemptTime = LocalDateTime.now(ZoneOffset.UTC);
        int nextAttempt = (task.getAttemptCount() == null ? 0 : task.getAttemptCount()) + 1;

        try {
            if (task.getRecipientEmail() == null || !task.getRecipientEmail().contains("@")) {
                throw new IllegalArgumentException("企业账号未配置有效的收件邮箱: " + task.getRecipientEmail());
            }
            emailDeliveryGateway.sendPlainText(task.getRecipientEmail(), task.getSubject(), task.getBodyText());
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;

            task.setStatus(STATUS_SENT);
            task.setAttemptCount(nextAttempt);
            task.setLastErrorType("");
            task.setLastErrorMessage("");
            task.setLastDurationMs(durationMs);
            task.setLastAttemptTime(attemptTime);
            task.setSentTime(attemptTime);
            task.setUpdateUserId(operatorId);
            task.setUpdateTime(attemptTime);
            emailDeliveryTaskMapper.updateById(task);

            log.info("询盘邮件提醒发送成功: workspaceId={}, siteId={}, inquiryId={}, taskId={}, recipient={}, attempt={}, durationMs={}",
                    task.getWorkspaceId(), task.getSiteId(), task.getSourceId(), task.getId(),
                    task.getRecipientEmail(), nextAttempt, durationMs);
        } catch (Exception ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            String errType = ex.getClass().getSimpleName();
            String errMsg = truncate(ex.getMessage() == null ? "邮件发送失败" : ex.getMessage(), 500);

            task.setStatus(STATUS_FAILED);
            task.setAttemptCount(nextAttempt);
            task.setLastErrorType(truncate(errType, 128));
            task.setLastErrorMessage(errMsg);
            task.setLastDurationMs(durationMs);
            task.setLastAttemptTime(attemptTime);
            task.setUpdateUserId(operatorId);
            task.setUpdateTime(attemptTime);
            emailDeliveryTaskMapper.updateById(task);

            log.warn("询盘邮件提醒发送失败（已保留可补发记录，不影响询盘）: workspaceId={}, siteId={}, inquiryId={}, taskId={}, recipient={}, attempt={}, durationMs={}, errorType={}, reason={}",
                    task.getWorkspaceId(), task.getSiteId(), task.getSourceId(), task.getId(),
                    task.getRecipientEmail(), nextAttempt, durationMs, errType, errMsg);
        }
    }

    private String resolveWorkspaceRecipientEmail(Long workspaceId) {
        List<EnterpriseAccount> accounts = enterpriseAccountMapper.selectList(
                new LambdaQueryWrapper<EnterpriseAccount>()
                        .eq(EnterpriseAccount::getWorkspaceId, workspaceId)
                        .orderByAsc(EnterpriseAccount::getId)
        );
        for (EnterpriseAccount account : accounts) {
            if (account.getUsername() != null && account.getUsername().contains("@")) {
                return account.getUsername().trim();
            }
        }
        return accounts.isEmpty() ? "" : accounts.get(0).getUsername();
    }

    private String buildInquiryEmailBody(SiteInquiry inquiry, String productLabel) {
        StringBuilder sb = new StringBuilder();
        sb.append("您收到一条新的外贸买家询盘：\n\n");
        sb.append("询盘编号：").append(inquiry.getId()).append("\n");
        sb.append("所属站点：").append(inquiry.getSiteNameSnapshot()).append(" (").append(inquiry.getSiteHost()).append(")\n");
        sb.append("咨询产品：").append(productLabel);
        if (inquiry.getProductModelSnapshot() != null && !inquiry.getProductModelSnapshot().isBlank()) {
            sb.append(" / 型号：").append(inquiry.getProductModelSnapshot());
        }
        sb.append("\n");
        sb.append("买家姓名：").append(inquiry.getBuyerName()).append("\n");
        sb.append("买家邮箱：").append(inquiry.getBuyerEmail()).append("\n");
        if (inquiry.getBuyerCompany() != null && !inquiry.getBuyerCompany().isBlank()) {
            sb.append("买家公司：").append(inquiry.getBuyerCompany()).append("\n");
        }
        if (inquiry.getBuyerPhone() != null && !inquiry.getBuyerPhone().isBlank()) {
            sb.append("联系电话：").append(inquiry.getBuyerPhone()).append("\n");
        }
        if (inquiry.getQuantity() != null && !inquiry.getQuantity().isBlank()) {
            sb.append("意向数量：").append(inquiry.getQuantity()).append("\n");
        }
        if (inquiry.getSourcePageUrl() != null && !inquiry.getSourcePageUrl().isBlank()) {
            sb.append("来源页面：").append(inquiry.getSourcePageUrl()).append("\n");
        }
        sb.append("\n买家留言：\n").append(inquiry.getMessage()).append("\n");
        return sb.toString();
    }

    private NotificationCenterResponse.NotificationItem toNotificationItem(WorkspaceNotification entity) {
        NotificationCenterResponse.NotificationItem item = new NotificationCenterResponse.NotificationItem();
        item.setId(String.valueOf(entity.getId()));
        item.setSiteId(entity.getSiteId() == null ? null : String.valueOf(entity.getSiteId()));
        item.setEventType(entity.getEventType());
        item.setSourceType(entity.getSourceType());
        item.setSourceId(String.valueOf(entity.getSourceId()));
        item.setTitle(entity.getTitle());
        item.setContent(entity.getContent());
        item.setRead(entity.getIsRead() != null && entity.getIsRead() == 1);
        item.setReadTime(entity.getReadTime());
        item.setCreateTime(entity.getCreateTime());
        return item;
    }

    private NotificationCenterResponse.EmailDeliveryItem toEmailItem(EmailDeliveryTask entity) {
        NotificationCenterResponse.EmailDeliveryItem item = new NotificationCenterResponse.EmailDeliveryItem();
        item.setId(String.valueOf(entity.getId()));
        item.setSiteId(entity.getSiteId() == null ? null : String.valueOf(entity.getSiteId()));
        item.setEventType(entity.getEventType());
        item.setSourceType(entity.getSourceType());
        item.setSourceId(String.valueOf(entity.getSourceId()));
        item.setRecipientEmail(entity.getRecipientEmail());
        item.setSubject(entity.getSubject());
        item.setStatus(entity.getStatus());
        item.setAttemptCount(entity.getAttemptCount() == null ? 0 : entity.getAttemptCount());
        item.setLastErrorType(entity.getLastErrorType());
        item.setLastErrorMessage(entity.getLastErrorMessage());
        item.setLastDurationMs(entity.getLastDurationMs() == null ? 0L : entity.getLastDurationMs());
        item.setLastAttemptTime(entity.getLastAttemptTime());
        item.setSentTime(entity.getSentTime());
        item.setCreateTime(entity.getCreateTime());
        return item;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return "";
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
