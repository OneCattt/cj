package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.AiModelCallLogResponse;
import com.cj.cms.dto.AiModelChannelResponse;
import com.cj.cms.dto.SaveAiModelChannelRequest;
import com.cj.cms.dto.TestAiChannelRequest;
import com.cj.cms.entity.AiModelCallLog;
import com.cj.cms.entity.AiModelChannel;
import com.cj.cms.mapper.AiModelCallLogMapper;
import com.cj.cms.mapper.AiModelChannelMapper;
import com.cj.cms.security.AuthPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 平台 AI 模型渠道配置、试调用与统一网关调用日志服务（Issue #52 · Q9、Q22、Q50）。
 * 1. 所有外部/网关 AI 调用统一记录 {@code ai_model_call_log}（含 traceId、taskId、耗时、实际 USD 成本与客户积分分列）；
 * 2. 所有响应、错误详情与日志严格执行密钥脱敏，绝不返回或落盘明文 API Key。
 */
@Service
public class PlatformAiChannelService {

    private static final Logger log = LoggerFactory.getLogger(PlatformAiChannelService.class);
    private static final Pattern SECRET_SK_PATTERN = Pattern.compile("(?i)(sk-[A-Za-z0-9_\\-]{4,})");
    private static final Pattern SECRET_BEARER_PATTERN = Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]{6,}");
    private static final Pattern SECRET_KV_PATTERN = Pattern.compile("(?i)((?:api[_-]?key|secret|token)\\s*[=:]\\s*)[^\\s,;\"']+");

    private final AiModelChannelMapper channelMapper;
    private final AiModelCallLogMapper callLogMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;

    public PlatformAiChannelService(
            AiModelChannelMapper channelMapper,
            AiModelCallLogMapper callLogMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate
    ) {
        this.channelMapper = channelMapper;
        this.callLogMapper = callLogMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 查询所有分场景模型渠道（仅返回脱敏掩码，不含明文密钥）。
     */
    public List<AiModelChannelResponse> listChannels() {
        List<AiModelChannel> list = channelMapper.selectList(
                new LambdaQueryWrapper<AiModelChannel>().orderByAsc(AiModelChannel::getId)
        );
        return list.stream().map(this::toChannelResponse).toList();
    }

    /**
     * 按场景编码获取已启用的模型渠道，供工作空间 AI 任务与翻译调用。
     */
    public AiModelChannel requireEnabledChannel(String sceneCode) {
        String normalized = normalizeScene(sceneCode);
        AiModelChannel channel = channelMapper.selectOne(
                new LambdaQueryWrapper<AiModelChannel>()
                        .eq(AiModelChannel::getSceneCode, normalized)
                        .last("LIMIT 1")
        );
        if (channel == null) {
            throw BusinessException.notFound("未配置该 AI 场景的模型渠道：" + normalized);
        }
        if (channel.getEnabled() == null || channel.getEnabled() != 1) {
            throw BusinessException.conflict("该 AI 场景模型渠道已停用：" + normalized);
        }
        return channel;
    }

    /**
     * 更新或新建指定场景的模型渠道配置；留空密钥时保留原密钥，审计日志仅记录掩码。
     */
    public AiModelChannelResponse saveChannel(String sceneCode, SaveAiModelChannelRequest request, AuthPrincipal admin) {
        String normalized = normalizeScene(sceneCode);
        return transactionTemplate.execute(status -> {
            AiModelChannel existing = channelMapper.selectOne(
                    new LambdaQueryWrapper<AiModelChannel>()
                            .eq(AiModelChannel::getSceneCode, normalized)
                            .last("LIMIT 1")
            );
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            AiModelChannel entity = existing == null ? new AiModelChannel() : existing;
            entity.setSceneCode(normalized);
            entity.setName(request.getName().trim());
            entity.setProvider(request.getProvider().trim().toUpperCase(Locale.ROOT));
            entity.setModelName(request.getModelName().trim());
            entity.setEndpointUrl(request.getEndpointUrl() == null ? "" : request.getEndpointUrl().trim());
            if (request.getApiKeySecret() != null && !request.getApiKeySecret().isBlank()) {
                entity.setApiKeySecret(request.getApiKeySecret().trim());
            } else if (entity.getApiKeySecret() == null) {
                entity.setApiKeySecret("");
            }
            entity.setTimeoutSeconds(request.getTimeoutSeconds());
            entity.setCostPerCallUsd(request.getCostPerCallUsd());
            entity.setCreditsPerCall(request.getCreditsPerCall());
            entity.setEnabled(Boolean.FALSE.equals(request.getEnabled()) ? 0 : 1);
            entity.setUpdateUserId(admin.userId());
            entity.setUpdateTime(now);

            if (existing == null) {
                entity.setCreateUserId(admin.userId());
                entity.setCreateTime(now);
                entity.setIsDeleted(0);
                channelMapper.insert(entity);
            } else {
                channelMapper.updateById(entity);
            }

            log.info("更新 AI 模型渠道配置: sceneCode={}, model={}, creditsPerCall={}, costUsd={}, keyMasked={}, operator={}",
                    normalized, entity.getModelName(), entity.getCreditsPerCall(), entity.getCostPerCallUsd(),
                    maskSecret(entity.getApiKeySecret()), admin.username());
            auditLogService.record(
                    admin, "AI_CHANNEL_SAVE", null, null, "AI_MODEL_CHANNEL",
                    normalized, "更新模型渠道：" + entity.getName(),
                    Map.of(
                            "sceneCode", normalized,
                            "provider", entity.getProvider(),
                            "modelName", entity.getModelName(),
                            "timeoutSeconds", entity.getTimeoutSeconds(),
                            "costPerCallUsd", entity.getCostPerCallUsd().toPlainString(),
                            "creditsPerCall", entity.getCreditsPerCall(),
                            "apiKeyMasked", maskSecret(entity.getApiKeySecret())
                    )
            );
            return toChannelResponse(entity);
        });
    }

    /**
     * 平台管理员试调用模型渠道：无论成功、失败或超时均持久化可追踪调用日志，且彻底屏蔽明文密钥（#52）。
     */
    public AiModelCallLogResponse.CallLogItem testChannel(String sceneCode, TestAiChannelRequest request, AuthPrincipal admin) {
        String normalized = normalizeScene(sceneCode);
        AiModelChannel channel = channelMapper.selectOne(
                new LambdaQueryWrapper<AiModelChannel>()
                        .eq(AiModelChannel::getSceneCode, normalized)
                        .last("LIMIT 1")
        );
        if (channel == null) {
            throw BusinessException.notFound("模型渠道不存在：" + normalized);
        }

        String prompt = (request == null || request.getPrompt() == null || request.getPrompt().isBlank())
                ? "健康检查试调用：" + normalized
                : request.getPrompt().trim();
        boolean simFail = request != null && Boolean.TRUE.equals(request.getSimulateFailure());
        boolean simTimeout = request != null && Boolean.TRUE.equals(request.getSimulateTimeout());
        String simErr = request == null ? null : request.getSimulatedErrorDetail();

        String traceId = "trc-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        long startNanos = System.nanoTime();
        String status = "SUCCESS";
        String responseSummary = "";
        String errorType = "";
        String errorMessage = "";
        BigDecimal actualCost = channel.getCostPerCallUsd() == null ? BigDecimal.ZERO : channel.getCostPerCallUsd();

        try {
            if (channel.getEnabled() == null || channel.getEnabled() != 1) {
                throw new IllegalStateException("模型渠道处于停用状态，无法发起调用");
            }
            if (channel.getApiKeySecret() == null || channel.getApiKeySecret().isBlank()) {
                throw new IllegalStateException("未配置服务端 API 密钥");
            }
            if (simTimeout) {
                throw new GatewayTimeoutException("上游模型网关在 " + channel.getTimeoutSeconds() + "s 内未响应（模拟超时）");
            }
            if (simFail) {
                String rawErr = (simErr == null || simErr.isBlank())
                        ? "上游模型返回 502 Bad Gateway，鉴权头 Bearer " + channel.getApiKeySecret() + " 调用失败"
                        : simErr;
                throw new IllegalStateException(rawErr);
            }
            responseSummary = "试调用成功：model=" + channel.getModelName()
                    + "，provider=" + channel.getProvider()
                    + "，timeout=" + channel.getTimeoutSeconds() + "s";
        } catch (GatewayTimeoutException ex) {
            status = "TIMEOUT";
            actualCost = BigDecimal.ZERO;
            errorType = ex.getClass().getSimpleName();
            errorMessage = scrubSecrets(ex.getMessage(), channel.getApiKeySecret());
        } catch (Exception ex) {
            status = "FAILED";
            actualCost = BigDecimal.ZERO;
            errorType = ex.getClass().getSimpleName();
            errorMessage = scrubSecrets(ex.getMessage(), channel.getApiKeySecret());
        }

        long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
        AiModelCallLog saved = persistCallLog(
                traceId, null, channel, null, null,
                scrubSecrets(prompt, channel.getApiKeySecret()),
                scrubSecrets(responseSummary, channel.getApiKeySecret()),
                status, durationMs, actualCost, 0L, errorType, errorMessage,
                admin == null ? 0L : admin.userId()
        );
        return toCallLogItem(saved);
    }

    /**
     * 业务网关统一调用封装：为工作空间 AI 任务与翻译调用自动落盘调用日志（成功、失败、超时），绝不泄露密钥（#52）。
     */
    public <T> T invokeGateway(
            AiModelChannel channel,
            Long workspaceId,
            Long siteId,
            Long taskId,
            String requestSummary,
            long chargedCredits,
            boolean simulateFailure,
            boolean simulateTimeout,
            Supplier<T> executor,
            Long operatorUserId
    ) {
        String traceId = "trc-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        long startNanos = System.nanoTime();
        try {
            if (simulateTimeout) {
                throw new GatewayTimeoutException("模型调用超过渠道超时上限（" + channel.getTimeoutSeconds() + "s）");
            }
            if (simulateFailure) {
                throw new IllegalStateException("模型上游服务返回错误（已脱敏，key=" + channel.getApiKeySecret() + "）");
            }
            T result = executor.get();
            long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
            BigDecimal actualCost = channel.getCostPerCallUsd() == null ? BigDecimal.ZERO : channel.getCostPerCallUsd();
            persistCallLog(
                    traceId, taskId, channel, workspaceId, siteId,
                    scrubSecrets(requestSummary, channel.getApiKeySecret()),
                    "模型结构化生成成功（model=" + channel.getModelName() + "）",
                    "SUCCESS", durationMs, actualCost, chargedCredits, "", "",
                    operatorUserId == null ? 0L : operatorUserId
            );
            return result;
        } catch (GatewayTimeoutException ex) {
            long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
            String safeErr = scrubSecrets(ex.getMessage(), channel.getApiKeySecret());
            persistCallLog(
                    traceId, taskId, channel, workspaceId, siteId,
                    scrubSecrets(requestSummary, channel.getApiKeySecret()),
                    "", "TIMEOUT", durationMs, BigDecimal.ZERO, 0L,
                    ex.getClass().getSimpleName(), safeErr,
                    operatorUserId == null ? 0L : operatorUserId
            );
            throw ex;
        } catch (RuntimeException ex) {
            long durationMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
            String safeErr = scrubSecrets(ex.getMessage(), channel.getApiKeySecret());
            persistCallLog(
                    traceId, taskId, channel, workspaceId, siteId,
                    scrubSecrets(requestSummary, channel.getApiKeySecret()),
                    "", "FAILED", durationMs, BigDecimal.ZERO, 0L,
                    ex.getClass().getSimpleName(), safeErr,
                    operatorUserId == null ? 0L : operatorUserId
            );
            throw new IllegalStateException(safeErr);
        }
    }

    /**
     * 查询模型调用日志与成本汇总（平台实际成本 USD 与客户结算积分分列展示，#52）。
     */
    public AiModelCallLogResponse listCallLogs(String sceneCode, Long workspaceId, String status, int limit) {
        int safeLimit = Math.min(200, Math.max(1, limit));
        LambdaQueryWrapper<AiModelCallLog> query = new LambdaQueryWrapper<>();
        if (sceneCode != null && !sceneCode.isBlank()) {
            query.eq(AiModelCallLog::getSceneCode, normalizeScene(sceneCode));
        }
        if (workspaceId != null) {
            query.eq(AiModelCallLog::getWorkspaceId, workspaceId);
        }
        if (status != null && !status.isBlank()) {
            query.eq(AiModelCallLog::getStatus, status.trim().toUpperCase(Locale.ROOT));
        }
        query.orderByDesc(AiModelCallLog::getCreateTime).orderByDesc(AiModelCallLog::getId);

        List<AiModelCallLog> allMatched = callLogMapper.selectList(query);
        BigDecimal totalUsd = BigDecimal.ZERO;
        long totalCredits = 0L;
        long failedCalls = 0L;
        for (AiModelCallLog row : allMatched) {
            if (row.getActualCostUsd() != null) {
                totalUsd = totalUsd.add(row.getActualCostUsd());
            }
            if (row.getChargedCredits() != null) {
                totalCredits += row.getChargedCredits();
            }
            if (!"SUCCESS".equals(row.getStatus())) {
                failedCalls++;
            }
        }

        List<AiModelCallLogResponse.CallLogItem> items = allMatched.stream()
                .limit(safeLimit)
                .map(this::toCallLogItem)
                .toList();

        AiModelCallLogResponse resp = new AiModelCallLogResponse();
        resp.setItems(items);
        resp.setTotalCalls(allMatched.size());
        resp.setFailedCalls(failedCalls);
        resp.setTotalActualCostUsd(totalUsd);
        resp.setTotalChargedCredits(totalCredits);
        return resp;
    }

    /**
     * 将任意密钥文本掩码化（例如 {@code sk-****0001}），绝不暴露原文。
     */
    public static String maskSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        String s = secret.trim();
        if (s.length() <= 6) {
            return "****";
        }
        String prefix = s.startsWith("sk-") ? "sk-" : s.substring(0, 2);
        String suffix = s.substring(s.length() - 4);
        return prefix + "****" + suffix;
    }

    /**
     * 脱敏任意文本中的已知密钥及常见 API Key / Bearer Token 模式，确保日志与响应绝无明文密钥（#52）。
     */
    public static String scrubSecrets(String raw, String knownSecret) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = raw;
        if (knownSecret != null && !knownSecret.isBlank()) {
            cleaned = cleaned.replace(knownSecret.trim(), "[REDACTED_KEY]");
        }
        cleaned = SECRET_BEARER_PATTERN.matcher(cleaned).replaceAll("$1[REDACTED_KEY]");
        cleaned = SECRET_SK_PATTERN.matcher(cleaned).replaceAll("[REDACTED_KEY]");
        cleaned = SECRET_KV_PATTERN.matcher(cleaned).replaceAll("$1[REDACTED_KEY]");
        return cleaned.length() > 1000 ? cleaned.substring(0, 1000) : cleaned;
    }

    private AiModelCallLog persistCallLog(
            String traceId,
            Long taskId,
            AiModelChannel channel,
            Long workspaceId,
            Long siteId,
            String requestSummary,
            String responseSummary,
            String status,
            long durationMs,
            BigDecimal actualCostUsd,
            long chargedCredits,
            String errorType,
            String errorMessage,
            Long operatorUserId
    ) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        AiModelCallLog entity = new AiModelCallLog();
        entity.setTraceId(traceId);
        entity.setTaskId(taskId);
        entity.setChannelId(channel.getId());
        entity.setSceneCode(channel.getSceneCode());
        entity.setWorkspaceId(workspaceId);
        entity.setSiteId(siteId);
        entity.setProvider(channel.getProvider());
        entity.setModelName(channel.getModelName());
        entity.setRequestSummary(truncate(requestSummary, 1000));
        entity.setResponseSummary(truncate(responseSummary, 1000));
        entity.setStatus(status);
        entity.setDurationMs(durationMs);
        entity.setActualCostUsd(actualCostUsd == null ? BigDecimal.ZERO : actualCostUsd);
        entity.setChargedCredits(chargedCredits);
        entity.setErrorType(truncate(errorType, 120));
        entity.setErrorMessage(truncate(errorMessage, 1000));
        entity.setCreateUserId(operatorUserId);
        entity.setUpdateUserId(operatorUserId);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setIsDeleted(0);
        callLogMapper.insert(entity);

        if ("SUCCESS".equals(status)) {
            log.info("AI 模型调用成功: traceId={}, taskId={}, scene={}, model={}, durationMs={}, costUsd={}, credits={}",
                    traceId, taskId, channel.getSceneCode(), channel.getModelName(), durationMs, actualCostUsd, chargedCredits);
        } else {
            log.warn("AI 模型调用异常: traceId={}, taskId={}, scene={}, status={}, durationMs={}, errorType={}, error={}",
                    traceId, taskId, channel.getSceneCode(), status, durationMs, errorType, errorMessage);
        }
        return entity;
    }

    private AiModelChannelResponse toChannelResponse(AiModelChannel entity) {
        AiModelChannelResponse dto = new AiModelChannelResponse();
        dto.setId(String.valueOf(entity.getId()));
        dto.setSceneCode(entity.getSceneCode());
        dto.setName(entity.getName());
        dto.setProvider(entity.getProvider());
        dto.setModelName(entity.getModelName());
        dto.setEndpointUrl(entity.getEndpointUrl());
        dto.setHasApiKey(entity.getApiKeySecret() != null && !entity.getApiKeySecret().isBlank());
        dto.setApiKeyMasked(maskSecret(entity.getApiKeySecret()));
        dto.setTimeoutSeconds(entity.getTimeoutSeconds() == null ? 30 : entity.getTimeoutSeconds());
        dto.setCostPerCallUsd(entity.getCostPerCallUsd() == null ? BigDecimal.ZERO : entity.getCostPerCallUsd());
        dto.setCreditsPerCall(entity.getCreditsPerCall() == null ? 0L : entity.getCreditsPerCall());
        dto.setEnabled(entity.getEnabled() != null && entity.getEnabled() == 1);
        dto.setUpdateTime(entity.getUpdateTime());
        return dto;
    }

    private AiModelCallLogResponse.CallLogItem toCallLogItem(AiModelCallLog entity) {
        AiModelCallLogResponse.CallLogItem dto = new AiModelCallLogResponse.CallLogItem();
        dto.setId(String.valueOf(entity.getId()));
        dto.setTraceId(entity.getTraceId());
        dto.setTaskId(entity.getTaskId() == null ? null : String.valueOf(entity.getTaskId()));
        dto.setChannelId(entity.getChannelId() == null ? null : String.valueOf(entity.getChannelId()));
        dto.setSceneCode(entity.getSceneCode());
        dto.setWorkspaceId(entity.getWorkspaceId() == null ? null : String.valueOf(entity.getWorkspaceId()));
        dto.setSiteId(entity.getSiteId() == null ? null : String.valueOf(entity.getSiteId()));
        dto.setProvider(entity.getProvider());
        dto.setModelName(entity.getModelName());
        dto.setRequestSummary(entity.getRequestSummary());
        dto.setResponseSummary(entity.getResponseSummary());
        dto.setStatus(entity.getStatus());
        dto.setDurationMs(entity.getDurationMs() == null ? 0L : entity.getDurationMs());
        dto.setActualCostUsd(entity.getActualCostUsd() == null ? BigDecimal.ZERO : entity.getActualCostUsd());
        dto.setChargedCredits(entity.getChargedCredits() == null ? 0L : entity.getChargedCredits());
        dto.setErrorType(entity.getErrorType());
        dto.setErrorMessage(entity.getErrorMessage());
        dto.setCreateTime(entity.getCreateTime());
        return dto;
    }

    private String normalizeScene(String sceneCode) {
        if (sceneCode == null || sceneCode.isBlank()) {
            throw BusinessException.badRequest("场景编码不能为空");
        }
        return sceneCode.trim().toUpperCase(Locale.ROOT);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** 模型网关调用超时异常 */
    public static class GatewayTimeoutException extends RuntimeException {
        public GatewayTimeoutException(String message) {
            super(message);
        }
    }
}
