package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SiteRevalidationTask;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteRevalidationTaskMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 访客站已发布页面缓存版本控制、按需刷新任务调度与重启恢复服务（Issue #79 · Q49）：
 * 1. 每次发布/回退/下架/共享区块/翻译/主题/SEO/域名/停服变更均原子递增 {@code site.cache_epoch} 并登记刷新任务；
 * 2. 仅在事务提交后推送 Next.js {@code POST /api/internal/revalidate}，绝不在未提交事务内污染缓存；
 * 3. 执行前二次核对最新 {@code cache_epoch}，旧版本任务晚到时标记 {@code SKIPPED_STALE} 绝不覆盖新版本；
 * 4. 启动时自动恢复滞留或超时的 {@code PENDING/RUNNING} 任务，并支持按站一键关闭静态缓存退回动态渲染。
 */
@Service
public class SiteCacheRevalidationService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SiteCacheRevalidationService.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final int TASK_TIMEOUT_SECONDS = 30;

    private final SiteMapper siteMapper;
    private final SiteCustomDomainMapper domainMapper;
    private final SiteRevalidationTaskMapper taskMapper;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public SiteCacheRevalidationService(
            SiteMapper siteMapper,
            SiteCustomDomainMapper domainMapper,
            SiteRevalidationTaskMapper taskMapper,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.domainMapper = domainMapper;
        this.taskMapper = taskMapper;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    /**
     * 应用重启恢复：扫描未完成或已超时的刷新任务，过期版本标记 SKIPPED_STALE，最新版本重新派发（#79）。
     */
    @Override
    public void run(ApplicationArguments args) {
        recoverPendingOrTimedOutTasks();
    }

    /**
     * 轻量公开站点元信息校验接口（先校验域名绑定、跳转与可用状态再允许读取对应 cacheEpoch 的缓存，#79）。
     */
    public Map<String, Object> resolvePublicSiteMeta(String rawHost) {
        String host = SitePagePublishService.normalizeHost(rawHost);
        if (host.isEmpty()) {
            throw BusinessException.notFound("站点不存在");
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        String primaryRedirectHost = null;
        if (site == null) {
            SiteCustomDomain customDomain = domainMapper.selectOne(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getDomainName, host)
                            .eq(SiteCustomDomain::getOwnershipVerified, 1)
                            .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                            .last("LIMIT 1")
            );
            if (customDomain != null) {
                site = siteMapper.selectById(customDomain.getSiteId());
                if (site != null
                        && (customDomain.getIsPrimary() == null || customDomain.getIsPrimary() != 1)
                        && (customDomain.getRedirectToPrimary() == null || customDomain.getRedirectToPrimary() == 1)) {
                    SiteCustomDomain primary = domainMapper.selectOne(
                            new LambdaQueryWrapper<SiteCustomDomain>()
                                    .eq(SiteCustomDomain::getSiteId, site.getId())
                                    .eq(SiteCustomDomain::getIsPrimary, 1)
                                    .eq(SiteCustomDomain::getOwnershipVerified, 1)
                                    .last("LIMIT 1")
                    );
                    if (primary != null && !primary.getDomainName().equalsIgnoreCase(host)) {
                        primaryRedirectHost = primary.getDomainName();
                    }
                }
            }
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (site == null || !site.isPubliclyAvailableAt(now)) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("siteId", String.valueOf(site.getId()));
        meta.put("host", host);
        meta.put("cacheEpoch", site.getCacheEpoch() == null ? 1L : site.getCacheEpoch());
        meta.put("staticCacheEnabled", site.getStaticCacheEnabled() == null || site.getStaticCacheEnabled() == 1);
        meta.put("defaultLanguage", site.getDefaultLanguage() == null ? "en" : site.getDefaultLanguage());
        if (primaryRedirectHost != null) {
            meta.put("primaryRedirectHost", primaryRedirectHost);
        }
        return meta;
    }

    /**
     * 原子递增站点缓存版本号、持久化刷新任务，并在事务提交后异步/同步派发 Next.js 按需刷新（#79）。
     */
    public SiteRevalidationTask bumpSiteCacheEpoch(
            Long workspaceId,
            Long siteId,
            String triggerReason,
            List<String> affectedPaths
    ) {
        if (siteId == null) {
            return null;
        }
        siteMapper.incrementCacheEpoch(siteId);
        Long latestEpoch = siteMapper.selectCurrentCacheEpoch(siteId);
        long targetEpoch = latestEpoch == null ? 1L : latestEpoch;

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SiteRevalidationTask task = new SiteRevalidationTask();
        task.setWorkspaceId(workspaceId == null ? 0L : workspaceId);
        task.setSiteId(siteId);
        task.setTargetEpoch(targetEpoch);
        task.setTriggerReason(triggerReason == null ? "CONTENT_CHANGE" : triggerReason);
        task.setPathsJson(serializePaths(affectedPaths));
        task.setStatus("PENDING");
        task.setAttemptCount(0);
        task.setLastError("");
        task.setTimeoutAt(now.plusSeconds(TASK_TIMEOUT_SECONDS));
        task.setCreateUserId(0L);
        task.setUpdateUserId(0L);
        task.setCreateTime(now);
        task.setUpdateTime(now);
        task.setIsDeleted(0);
        taskMapper.insert(task);

        final Long taskId = task.getId();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchRevalidationTask(taskId);
                }
            });
        } else {
            dispatchRevalidationTask(taskId);
        }
        return task;
    }

    /**
     * 执行单个刷新任务（含防旧版本覆盖校验、超时判定、重试与失败终态落库）。
     */
    public SiteRevalidationTask dispatchRevalidationTask(Long taskId) {
        SiteRevalidationTask task = taskMapper.selectById(taskId);
        if (task == null) {
            return null;
        }
        Long currentEpoch = siteMapper.selectCurrentCacheEpoch(task.getSiteId());
        if (currentEpoch != null && task.getTargetEpoch() != null && task.getTargetEpoch() < currentEpoch) {
            // 新版本已生效，旧任务晚到严禁覆盖新版本缓存
            markTaskTerminal(task, "SKIPPED_STALE", "跳过旧版本刷新任务：targetEpoch=" + task.getTargetEpoch() + " < currentEpoch=" + currentEpoch);
            return task;
        }

        String internalUrl = cjProperties.getWebsite().getInternalUrl();
        if (internalUrl == null || internalUrl.isBlank()) {
            // 未配置 Next.js 回调地址时，cacheEpoch 已在数据库原子切换，直接标记 SUCCEEDED
            task.setAttemptCount((task.getAttemptCount() == null ? 0 : task.getAttemptCount()) + 1);
            markTaskTerminal(task, "SUCCEEDED", "");
            return task;
        }

        String endpoint = internalUrl.replaceAll("/+$", "") + "/api/internal/revalidate";
        long timeoutMs = Math.max(300L, cjProperties.getWebsite().getRevalidateTimeoutMs());
        int startAttempt = task.getAttemptCount() == null ? 0 : task.getAttemptCount();

        for (int attempt = startAttempt + 1; attempt <= MAX_ATTEMPTS; attempt++) {
            // 每次重试前再次确认未被更新版本超越
            Long latest = siteMapper.selectCurrentCacheEpoch(task.getSiteId());
            if (latest != null && task.getTargetEpoch() < latest) {
                markTaskTerminal(task, "SKIPPED_STALE", "重试期间被新版本超越：currentEpoch=" + latest);
                return task;
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            task.setStatus("RUNNING");
            task.setAttemptCount(attempt);
            task.setTimeoutAt(now.plusSeconds(TASK_TIMEOUT_SECONDS));
            task.setUpdateTime(now);
            taskMapper.updateById(task);

            try {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("siteId", String.valueOf(task.getSiteId()));
                body.put("targetEpoch", task.getTargetEpoch());
                body.put("reason", task.getTriggerReason());
                body.put("paths", parsePaths(task.getPathsJson()));

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(endpoint))
                        .timeout(Duration.ofMillis(timeoutMs))
                        .header("Content-Type", "application/json")
                        .header("X-Revalidate-Secret", cjProperties.getWebsite().getRevalidateSecret() == null ? "" : cjProperties.getWebsite().getRevalidateSecret())
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                        .build();

                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    markTaskTerminal(task, "SUCCEEDED", "");
                    log.info("访客站按需缓存刷新成功: siteId={}, targetEpoch={}, taskId={}, attempt={}",
                            task.getSiteId(), task.getTargetEpoch(), task.getId(), attempt);
                    return task;
                }
                String err = "HTTP " + resp.statusCode();
                task.setLastError(err);
                log.warn("访客站按需刷新返回非 2xx: siteId={}, targetEpoch={}, taskId={}, attempt={}, error={}",
                        task.getSiteId(), task.getTargetEpoch(), task.getId(), attempt, err);
            } catch (Exception ex) {
                String err = ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "" : ex.getMessage());
                task.setLastError(err.length() > 480 ? err.substring(0, 480) : err);
                log.warn("访客站按需刷新调用异常: siteId={}, targetEpoch={}, taskId={}, attempt={}, reason={}",
                        task.getSiteId(), task.getTargetEpoch(), task.getId(), attempt, task.getLastError());
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        // 达到重试上限后落入 FAILED 终态；访客站因 cacheEpoch 隔离仍可自动降级按最新有效发布内容动态渲染
        markTaskTerminal(task, "FAILED", task.getLastError());
        return task;
    }

    /**
     * 恢复未完成或已超时的刷新任务（重启恢复 / 定时补偿调用）。
     */
    public Map<String, Object> recoverPendingOrTimedOutTasks() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<SiteRevalidationTask> stuck = taskMapper.selectList(
                new LambdaQueryWrapper<SiteRevalidationTask>()
                        .and(w -> w.eq(SiteRevalidationTask::getStatus, "PENDING")
                                .or(r -> r.eq(SiteRevalidationTask::getStatus, "RUNNING")
                                        .lt(SiteRevalidationTask::getTimeoutAt, now)))
                        .orderByAsc(SiteRevalidationTask::getId)
                        .last("LIMIT 100")
        );
        int recovered = 0;
        int skippedStale = 0;
        int failed = 0;
        for (SiteRevalidationTask t : stuck) {
            SiteRevalidationTask updated = dispatchRevalidationTask(t.getId());
            if (updated == null) continue;
            if ("SKIPPED_STALE".equals(updated.getStatus())) skippedStale++;
            else if ("SUCCEEDED".equals(updated.getStatus())) recovered++;
            else failed++;
        }
        return Map.of("scanned", stuck.size(), "recovered", recovered, "skippedStale", skippedStale, "failed", failed);
    }

    /**
     * 按站切换静态缓存开关（关闭后访客站立即退回纯动态渲染，无需重启，#79）。
     */
    public Map<String, Object> updateSiteCacheSettings(Long siteId, boolean staticCacheEnabled, AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return transactionTemplate.execute(status -> {
            Site site = siteMapper.selectByIdForUpdate(siteId);
            if (site == null || !principal.workspaceId().equals(site.getWorkspaceId())) {
                throw BusinessException.notFound("站点不存在或无权访问");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            site.setStaticCacheEnabled(staticCacheEnabled ? 1 : 0);
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            SiteRevalidationTask task = bumpSiteCacheEpoch(
                    site.getWorkspaceId(),
                    site.getId(),
                    staticCacheEnabled ? "STATIC_CACHE_ENABLED" : "STATIC_CACHE_DISABLED",
                    List.of("/", "/products", "/articles")
            );
            return Map.of(
                    "siteId", String.valueOf(site.getId()),
                    "staticCacheEnabled", staticCacheEnabled,
                    "cacheEpoch", task == null ? (site.getCacheEpoch() == null ? 1L : site.getCacheEpoch()) : task.getTargetEpoch()
            );
        });
    }

    /** 查询指定站点最近的按需刷新任务记录 */
    public List<Map<String, Object>> listRevalidationTasks(Long siteId, AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        Site site = siteMapper.selectById(siteId);
        if (site == null || !principal.workspaceId().equals(site.getWorkspaceId())) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return taskMapper.selectList(
                new LambdaQueryWrapper<SiteRevalidationTask>()
                        .eq(SiteRevalidationTask::getSiteId, siteId)
                        .orderByDesc(SiteRevalidationTask::getId)
                        .last("LIMIT 50")
        ).stream().map(t -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", String.valueOf(t.getId()));
            row.put("siteId", String.valueOf(t.getSiteId()));
            row.put("targetEpoch", t.getTargetEpoch());
            row.put("triggerReason", t.getTriggerReason());
            row.put("status", t.getStatus());
            row.put("attemptCount", t.getAttemptCount());
            row.put("lastError", t.getLastError() == null ? "" : t.getLastError());
            row.put("createTime", t.getCreateTime());
            row.put("completedAt", t.getCompletedAt());
            return row;
        }).toList();
    }

    private void markTaskTerminal(SiteRevalidationTask task, String status, String errorMsg) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        task.setStatus(status);
        task.setLastError(errorMsg == null ? "" : (errorMsg.length() > 480 ? errorMsg.substring(0, 480) : errorMsg));
        task.setCompletedAt(now);
        task.setUpdateTime(now);
        taskMapper.updateById(task);
    }

    private String serializePaths(List<String> paths) {
        try {
            return objectMapper.writeValueAsString(paths == null ? List.of("/") : paths);
        } catch (Exception ex) {
            return "[\"/\"]";
        }
    }

    private List<String> parsePaths(String json) {
        if (json == null || json.isBlank()) {
            return List.of("/");
        }
        try {
            return objectMapper.readValue(json, objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception ex) {
            return List.of("/");
        }
    }
}
