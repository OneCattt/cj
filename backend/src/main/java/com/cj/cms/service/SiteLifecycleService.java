package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ExpiryScanResultResponse;
import com.cj.cms.dto.PlatformSiteItemResponse;
import com.cj.cms.dto.RenewSiteRequest;
import com.cj.cms.dto.SiteRenewalRecordResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteRenewalRecord;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteRenewalRecordMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.storage.MediaStorageGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 站点生命周期管理服务：手工停服/恢复、回收站软删/恢复、到期提醒巡检与幂等手动续期（Issues #11、#12 · Q23、Q28、Q29、Q56、ADR-0004）。
 * 所有状态限制正交生效：恢复回收站不解除手工停服，续期仅解除到期停服而不解除手工停服或回收站状态。
 */
@Service
public class SiteLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(SiteLifecycleService.class);
    private static final long GRACE_PERIOD_DAYS = 7L;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final SiteMapper siteMapper;
    private final WorkspaceMapper workspaceMapper;
    private final SiteRenewalRecordMapper renewalRecordMapper;
    private final WorkspaceNotificationService notificationService;
    private final SystemAuditLogService auditLogService;
    private final MediaStorageGateway mediaStorageGateway;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final TransactionTemplate transactionTemplate;

    public SiteLifecycleService(
            SiteMapper siteMapper,
            WorkspaceMapper workspaceMapper,
            SiteRenewalRecordMapper renewalRecordMapper,
            WorkspaceNotificationService notificationService,
            SystemAuditLogService auditLogService,
            MediaStorageGateway mediaStorageGateway,
            SiteCacheRevalidationService siteCacheRevalidationService,
            TransactionTemplate transactionTemplate
    ) {
        this.siteMapper = siteMapper;
        this.workspaceMapper = workspaceMapper;
        this.renewalRecordMapper = renewalRecordMapper;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.mediaStorageGateway = mediaStorageGateway;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 平台管理员手工停服或恢复指定站点：仅变更 {@code manual_suspended}，不影响到期状态与回收站（Issue #11 · ADR-0004）。
     */
    public PlatformSiteItemResponse setManualSuspended(
            Long siteId,
            boolean suspended,
            String reason,
            AuthPrincipal operator
    ) {
        return transactionTemplate.execute(status -> {
            Site site = siteMapper.selectByIdForUpdate(siteId);
            if (site == null) {
                throw BusinessException.notFound("站点不存在");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            site.setManualSuspended(suspended ? 1 : 0);
            site.recomputeServiceStatus();
            site.setUpdateUserId(operator.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            auditLogService.record(
                    operator,
                    suspended ? "SITE_MANUAL_SUSPEND" : "SITE_MANUAL_RESUME",
                    site.getWorkspaceId(),
                    site.getId(),
                    "SITE",
                    String.valueOf(site.getId()),
                    reason,
                    Map.of(
                            "siteName", site.getName(),
                            "manualSuspended", suspended,
                            "serviceStatus", site.getServiceStatus()
                    )
            );
            log.info("站点手工停服状态变更: operator={}, siteId={}, manualSuspended={}, serviceStatus={}",
                    operator.username(), site.getId(), suspended, site.getServiceStatus());
            if (suspended) {
                mediaStorageGateway.revokeAllPublishedDisplayForSite(site.getWorkspaceId(), site.getId());
            }
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    site.getWorkspaceId(), site.getId(), suspended ? "SITE_MANUAL_SUSPEND" : "SITE_MANUAL_RESUME", List.of("/", "/products", "/articles")
            );
            return toPlatformSiteItem(site);
        });
    }

    /**
     * 将站点逻辑移入回收站：立即停止公开访问、隐藏于常规列表，完整保留历史内容、版本与询盘（Issue #11 · Q28）。
     */
    public PlatformSiteItemResponse moveToRecycleBin(Long siteId, String reason, AuthPrincipal operator) {
        return transactionTemplate.execute(status -> {
            Site site = siteMapper.selectByIdForUpdate(siteId);
            if (site == null) {
                throw BusinessException.notFound("站点不存在");
            }
            verifySitePermission(site, operator);

            if (site.getInRecycleBin() == null || site.getInRecycleBin() == 0) {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                site.setInRecycleBin(1);
                site.setDeletedAt(now);
                site.recomputeServiceStatus();
                site.setUpdateUserId(operator.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);

                auditLogService.record(
                        operator,
                        "SITE_RECYCLE",
                        site.getWorkspaceId(),
                        site.getId(),
                        "SITE",
                        String.valueOf(site.getId()),
                        reason,
                        Map.of(
                                "siteName", site.getName(),
                                "manualSuspended", site.getManualSuspended() != null && site.getManualSuspended() == 1,
                                "serviceStatus", site.getServiceStatus()
                        )
                );
                log.info("站点移入回收站: operator={}, siteId={}, siteName={}",
                        operator.username(), site.getId(), site.getName());
                mediaStorageGateway.revokeAllPublishedDisplayForSite(site.getWorkspaceId(), site.getId());
                siteCacheRevalidationService.bumpSiteCacheEpoch(
                        site.getWorkspaceId(), site.getId(), "SITE_RECYCLE", List.of("/", "/products", "/articles")
                );
            }
            return toPlatformSiteItem(site);
        });
    }

    /**
     * 从回收站恢复站点：仅解除回收站标记，绝不解除手工停服或到期停服限制（Issue #11 · Q28、ADR-0004）。
     */
    public PlatformSiteItemResponse restoreFromRecycleBin(Long siteId, String reason, AuthPrincipal operator) {
        return transactionTemplate.execute(status -> {
            Site site = siteMapper.selectByIdForUpdate(siteId);
            if (site == null) {
                throw BusinessException.notFound("站点不存在");
            }
            verifySitePermission(site, operator);

            if (site.getInRecycleBin() != null && site.getInRecycleBin() == 1) {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                site.setInRecycleBin(0);
                site.setDeletedAt(null);
                // 恢复时同样检查是否已超过宽限期，避免跳过有效期校验（ADR-0004）
                if (site.getExpireTime() != null && now.isAfter(site.getExpireTime().plusDays(GRACE_PERIOD_DAYS))) {
                    site.setExpiredSuspended(1);
                }
                site.recomputeServiceStatus();
                site.setUpdateUserId(operator.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);

                auditLogService.record(
                        operator,
                        "SITE_RESTORE",
                        site.getWorkspaceId(),
                        site.getId(),
                        "SITE",
                        String.valueOf(site.getId()),
                        reason,
                        Map.of(
                                "siteName", site.getName(),
                                "manualSuspended", site.getManualSuspended() != null && site.getManualSuspended() == 1,
                                "expiredSuspended", site.getExpiredSuspended() != null && site.getExpiredSuspended() == 1,
                                "serviceStatus", site.getServiceStatus()
                        )
                );
                log.info("站点从回收站恢复: operator={}, siteId={}, serviceStatus={}",
                        operator.username(), site.getId(), site.getServiceStatus());
                siteCacheRevalidationService.bumpSiteCacheEpoch(
                        site.getWorkspaceId(), site.getId(), "SITE_RESTORE", List.of("/", "/products", "/articles")
                );
            }
            return toPlatformSiteItem(site);
        });
    }

    /**
     * 平台管理员手动续期站点（生产默认使用当前 UTC 时刻）。
     */
    public SiteRenewalRecordResponse renewSite(Long siteId, RenewSiteRequest request, AuthPrincipal operator) {
        return renewSiteAt(siteId, request, operator, LocalDateTime.now(ZoneOffset.UTC));
    }

    /**
     * 按指定 UTC 时刻执行手动续期（Q29、Q56、ADR-0004）：
     * - 未到期及 7 天宽限期内从原到期时间延长；
     * - 超过 7 天宽限期从实际续期时刻起算；
     * - 重复提交同一 requestKey 幂等返回原流水，不重复延长；
     * - 续期仅解除 expired_suspended，绝不解除 manual_suspended 或 in_recycle_bin。
     */
    public SiteRenewalRecordResponse renewSiteAt(
            Long siteId,
            RenewSiteRequest request,
            AuthPrincipal operator,
            LocalDateTime nowUtc
    ) {
        String requestKey = request.getRequestKey().trim();
        String periodUnit = request.getPeriodUnit().trim();
        int periodCount = request.getPeriodCount();

        try {
            return transactionTemplate.execute(status -> {
                Site site = siteMapper.selectByIdForUpdate(siteId);
                if (site == null) {
                    throw BusinessException.notFound("站点不存在");
                }

                SiteRenewalRecord existing = findRenewalByKey(site.getId(), requestKey);
                if (existing != null) {
                    return toRenewalResponse(existing, site.getServiceStatus(), false);
                }

                LocalDateTime previousExpire = site.getExpireTime() != null ? site.getExpireTime() : nowUtc;
                boolean withinGrace = !nowUtc.isAfter(previousExpire.plusDays(GRACE_PERIOD_DAYS));
                LocalDateTime baseTime = withinGrace ? previousExpire : nowUtc;
                String baseRule = withinGrace ? "FROM_PREVIOUS_EXPIRE" : "FROM_RENEWED_AT";

                LocalDateTime newExpire = "YEAR".equals(periodUnit)
                        ? baseTime.plusYears(periodCount)
                        : baseTime.plusMonths(periodCount);

                site.setExpireTime(newExpire);
                if (!nowUtc.isAfter(newExpire.plusDays(GRACE_PERIOD_DAYS))) {
                    site.setExpiredSuspended(0);
                }
                site.recomputeServiceStatus();
                site.setUpdateUserId(operator.userId());
                site.setUpdateTime(nowUtc);
                siteMapper.updateById(site);

                SiteRenewalRecord record = new SiteRenewalRecord();
                record.setWorkspaceId(site.getWorkspaceId());
                record.setSiteId(site.getId());
                record.setRequestKey(requestKey);
                record.setPeriodUnit(periodUnit);
                record.setPeriodCount(periodCount);
                record.setPreviousExpireTime(previousExpire);
                record.setRenewedAt(nowUtc);
                record.setBaseTimeRule(baseRule);
                record.setNewExpireTime(newExpire);
                record.setOperatorId(operator.userId());
                record.setOperatorUsername(operator.username());
                record.setRemark(request.getRemark() == null ? "" : request.getRemark().trim());
                record.setCreateUserId(operator.userId());
                record.setUpdateUserId(operator.userId());
                record.setCreateTime(nowUtc);
                record.setUpdateTime(nowUtc);
                record.setIsDeleted(0);
                renewalRecordMapper.insert(record);

                auditLogService.record(
                        operator,
                        "SITE_RENEW",
                        site.getWorkspaceId(),
                        site.getId(),
                        "SITE",
                        String.valueOf(site.getId()),
                        request.getRemark(),
                        Map.of(
                                "requestKey", requestKey,
                                "periodUnit", periodUnit,
                                "periodCount", periodCount,
                                "previousExpireTime", previousExpire.toString(),
                                "newExpireTime", newExpire.toString(),
                                "baseTimeRule", baseRule,
                                "serviceStatus", site.getServiceStatus()
                        )
                );

                log.info("站点手动续期成功: operator={}, siteId={}, {} -> {}, rule={}, serviceStatus={}",
                        operator.username(), site.getId(), previousExpire, newExpire, baseRule, site.getServiceStatus());
                return toRenewalResponse(record, site.getServiceStatus(), true);
            });
        } catch (DuplicateKeyException dupEx) {
            Site site = siteMapper.selectById(siteId);
            SiteRenewalRecord existing = findRenewalByKey(siteId, requestKey);
            if (existing != null) {
                return toRenewalResponse(existing, site == null ? "" : site.getServiceStatus(), false);
            }
            throw dupEx;
        }
    }

    /**
     * 查询指定站点的手动续期流水（按续期时间倒序）。
     */
    public List<SiteRenewalRecordResponse> listRenewalRecords(Long siteId) {
        Site site = siteMapper.selectById(siteId);
        if (site == null) {
            throw BusinessException.notFound("站点不存在");
        }
        return renewalRecordMapper.selectList(
                        new LambdaQueryWrapper<SiteRenewalRecord>()
                                .eq(SiteRenewalRecord::getSiteId, siteId)
                                .orderByDesc(SiteRenewalRecord::getRenewedAt)
                                .orderByDesc(SiteRenewalRecord::getId)
                ).stream()
                .map(rec -> toRenewalResponse(rec, site.getServiceStatus(), false))
                .toList();
    }

    /**
     * 定时巡检：每小时执行一次到期提醒与超宽限期自动停服检查（幂等可重入，Q29、Q57）。
     */
    @Scheduled(cron = "0 0 * * * *")
    public void scheduledExpiryCheck() {
        runExpiryCheckAt(LocalDateTime.now(ZoneOffset.UTC), null);
    }

    /**
     * 执行一次全平台站点到期提醒与宽限期停服巡检（支持指定基准时间，便于精确验证与人工触发）。
     */
    public ExpiryScanResultResponse runExpiryCheckAt(LocalDateTime nowUtc, AuthPrincipal triggerOperator) {
        List<Site> sites = siteMapper.selectList(
                new LambdaQueryWrapper<Site>().isNotNull(Site::getExpireTime)
        );
        int reminded30d = 0;
        int reminded7d = 0;
        int suspendedCount = 0;

        for (Site candidate : sites) {
            SiteScanOutcome outcome = evaluateSingleSiteExpiry(candidate.getId(), nowUtc, triggerOperator);
            if (outcome.reminded30d()) reminded30d++;
            if (outcome.reminded7d()) reminded7d++;
            if (outcome.suspended()) suspendedCount++;
        }

        ExpiryScanResultResponse result = new ExpiryScanResultResponse();
        result.setCheckedSites(sites.size());
        result.setReminded30dCount(reminded30d);
        result.setReminded7dCount(reminded7d);
        result.setExpiredSuspendedCount(suspendedCount);
        return result;
    }

    private SiteScanOutcome evaluateSingleSiteExpiry(
            Long siteId,
            LocalDateTime nowUtc,
            AuthPrincipal triggerOperator
    ) {
        // 悲观行锁重读最新 expire_time，防止续期后旧停服任务误停（Q29）
        Site lockedSite = transactionTemplate.execute(status -> {
            Site site = siteMapper.selectByIdForUpdate(siteId);
            if (site == null || site.getExpireTime() == null) {
                return null;
            }
            LocalDateTime graceEnd = site.getExpireTime().plusDays(GRACE_PERIOD_DAYS);
            if (nowUtc.isAfter(graceEnd) && (site.getExpiredSuspended() == null || site.getExpiredSuspended() == 0)) {
                site.setExpiredSuspended(1);
                site.recomputeServiceStatus();
                site.setUpdateUserId(triggerOperator == null ? 0L : triggerOperator.userId());
                site.setUpdateTime(nowUtc);
                siteMapper.updateById(site);

                auditLogService.record(
                        triggerOperator,
                        "SITE_EXPIRE_SUSPEND",
                        site.getWorkspaceId(),
                        site.getId(),
                        "SITE",
                        String.valueOf(site.getId()),
                        "超过 7 天续期宽限期自动停服",
                        Map.of(
                                "siteName", site.getName(),
                                "expireTime", site.getExpireTime().toString(),
                                "graceEndTime", graceEnd.toString()
                        )
                );
                return site;
            }
            return site;
        });

        if (lockedSite == null || lockedSite.getExpireTime() == null) {
            return new SiteScanOutcome(false, false, false);
        }

        // 回收站中的站点不对外发常规续期提醒
        boolean inRecycleBin = lockedSite.getInRecycleBin() != null && lockedSite.getInRecycleBin() == 1;
        LocalDateTime expireTime = lockedSite.getExpireTime();
        LocalDateTime graceEnd = expireTime.plusDays(GRACE_PERIOD_DAYS);
        String expireDateKey = expireTime.format(DATE_FMT);

        boolean suspendedNow = false;
        boolean reminded30d = false;
        boolean reminded7d = false;

        if (nowUtc.isAfter(graceEnd)) {
            suspendedNow = lockedSite.getExpiredSuspended() != null && lockedSite.getExpiredSuspended() == 1;
            if (!inRecycleBin && suspendedNow) {
                notificationService.dispatchBusinessNotification(
                        lockedSite.getWorkspaceId(),
                        lockedSite.getId(),
                        "SITE_EXPIRED_SUSPENDED",
                        "SITE_EXPIRED_SUSPENDED:" + lockedSite.getId() + ":" + expireDateKey,
                        "SITE",
                        lockedSite.getId(),
                        "站点已到期停服：" + lockedSite.getName(),
                        "站点「" + lockedSite.getName() + "」已超过 7 天续期宽限期并暂停访问，数据已完整保留，请联系平台管理员续期恢复。",
                        "[" + lockedSite.getName() + "] 站点已到期停服通知",
                        "您的独立站「" + lockedSite.getName() + "」（" + lockedSite.getTestDomain() + "）已超过到期宽限期，现已自动暂停对外访问，站点内容与询盘数据均已保留。续期后将自动恢复。"
                );
            }
            return new SiteScanOutcome(false, false, suspendedNow);
        }

        if (!inRecycleBin && !nowUtc.isAfter(expireTime)) {
            long hoursRemaining = Duration.between(nowUtc, expireTime).toHours();
            long daysRemaining = (hoursRemaining + 23) / 24;
            if (daysRemaining <= 7) {
                notificationService.dispatchBusinessNotification(
                        lockedSite.getWorkspaceId(),
                        lockedSite.getId(),
                        "SITE_EXPIRING_7D",
                        "SITE_EXPIRING_7D:" + lockedSite.getId() + ":" + expireDateKey,
                        "SITE",
                        lockedSite.getId(),
                        "【强提醒】站点将在 " + daysRemaining + " 天内到期：" + lockedSite.getName(),
                        "站点「" + lockedSite.getName() + "」将于 " + expireDateKey + " 到期（到期后含 7 天宽限期），请尽快联系平台管理员续期。",
                        "【强提醒】独立站 " + lockedSite.getName() + " 即将到期",
                        "您的独立站「" + lockedSite.getName() + "」将于 " + expireDateKey + " 到期，请及时续期以免超过 7 天宽限期后停服。"
                );
                reminded7d = true;
            } else if (daysRemaining <= 30) {
                notificationService.dispatchBusinessNotification(
                        lockedSite.getWorkspaceId(),
                        lockedSite.getId(),
                        "SITE_EXPIRING_30D",
                        "SITE_EXPIRING_30D:" + lockedSite.getId() + ":" + expireDateKey,
                        "SITE",
                        lockedSite.getId(),
                        "站点到期提醒：" + lockedSite.getName() + " 将于 " + expireDateKey + " 到期",
                        "站点「" + lockedSite.getName() + "」将在 30 天内到期，请提前安排续期。",
                        "独立站 " + lockedSite.getName() + " 30 天到期提醒",
                        "您的独立站「" + lockedSite.getName() + "」将于 " + expireDateKey + " 到期，请提前联系平台管理员续期。"
                );
                reminded30d = true;
            }
        }
        return new SiteScanOutcome(reminded30d, reminded7d, false);
    }

    private void verifySitePermission(Site site, AuthPrincipal operator) {
        if (AuthPrincipal.ROLE_PLATFORM_ADMIN.equals(operator.effectiveOperatorType())
                && !operator.isImpersonating()) {
            return;
        }
        if (operator.workspaceId() == null || !operator.workspaceId().equals(site.getWorkspaceId())) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
    }

    private SiteRenewalRecord findRenewalByKey(Long siteId, String requestKey) {
        return renewalRecordMapper.selectOne(
                new LambdaQueryWrapper<SiteRenewalRecord>()
                        .eq(SiteRenewalRecord::getSiteId, siteId)
                        .eq(SiteRenewalRecord::getRequestKey, requestKey)
                        .last("LIMIT 1")
        );
    }

    private SiteRenewalRecordResponse toRenewalResponse(
            SiteRenewalRecord rec,
            String siteServiceStatus,
            boolean newlyCreated
    ) {
        SiteRenewalRecordResponse resp = new SiteRenewalRecordResponse();
        resp.setId(String.valueOf(rec.getId()));
        resp.setWorkspaceId(String.valueOf(rec.getWorkspaceId()));
        resp.setSiteId(String.valueOf(rec.getSiteId()));
        resp.setRequestKey(rec.getRequestKey());
        resp.setPeriodUnit(rec.getPeriodUnit());
        resp.setPeriodCount(rec.getPeriodCount() == null ? 1 : rec.getPeriodCount());
        resp.setPreviousExpireTime(rec.getPreviousExpireTime());
        resp.setRenewedAt(rec.getRenewedAt());
        resp.setBaseTimeRule(rec.getBaseTimeRule());
        resp.setNewExpireTime(rec.getNewExpireTime());
        resp.setOperatorUsername(rec.getOperatorUsername());
        resp.setRemark(rec.getRemark());
        resp.setSiteServiceStatus(siteServiceStatus);
        resp.setNewlyCreated(newlyCreated);
        return resp;
    }

    private PlatformSiteItemResponse toPlatformSiteItem(Site site) {
        Workspace ws = workspaceMapper.selectById(site.getWorkspaceId());
        PlatformSiteItemResponse item = new PlatformSiteItemResponse();
        item.setSiteId(String.valueOf(site.getId()));
        item.setWorkspaceId(String.valueOf(site.getWorkspaceId()));
        item.setWorkspaceCode(ws == null ? "" : ws.getCode());
        item.setEnterpriseName(ws == null ? "" : ws.getEnterpriseName());
        item.setSiteName(site.getName());
        item.setSlug(site.getSlug());
        item.setTestDomain(site.getTestDomain());
        item.setServiceStatus(site.getServiceStatus());
        item.setManualSuspended(site.getManualSuspended() != null && site.getManualSuspended() == 1);
        item.setExpiredSuspended(site.getExpiredSuspended() != null && site.getExpiredSuspended() == 1);
        item.setInRecycleBin(site.getInRecycleBin() != null && site.getInRecycleBin() == 1);
        item.setExpireTime(site.getExpireTime());
        item.setDeletedAt(site.getDeletedAt());
        item.setPublishStatus(site.getPublishStatus());
        item.setDefaultLanguage(site.getDefaultLanguage());
        item.setCreateTime(site.getCreateTime());
        return item;
    }

    private record SiteScanOutcome(boolean reminded30d, boolean reminded7d, boolean suspended) {
    }
}
