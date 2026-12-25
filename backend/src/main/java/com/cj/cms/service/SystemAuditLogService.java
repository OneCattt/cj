package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.dto.AuditLogPageResponse;
import com.cj.cms.entity.SystemAuditLog;
import com.cj.cms.mapper.SystemAuditLogMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * 系统操作审计日志与代运营操作留痕服务（Issues #8、#9、#10 · Q22、Q23、Q24）。
 * 代运营期间始终记录实际平台管理员身份、代运营会话 ID、登记原因与目标工作空间/对象。
 */
@Service
public class SystemAuditLogService {

    private static final Logger log = LoggerFactory.getLogger(SystemAuditLogService.class);

    private final SystemAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public SystemAuditLogService(SystemAuditLogMapper auditLogMapper, ObjectMapper objectMapper) {
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 记录一条审计日志。
     */
    public void record(
            AuthPrincipal operator,
            String action,
            Long targetWorkspaceId,
            Long targetSiteId,
            String targetType,
            String targetId,
            String reason,
            Map<String, Object> detail
    ) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SystemAuditLog entity = new SystemAuditLog();
        if (operator != null) {
            entity.setOperatorType(operator.effectiveOperatorType());
            entity.setOperatorId(operator.userId());
            entity.setOperatorUsername(operator.username());
            entity.setOperatorDisplayName(operator.displayName());
            entity.setImpersonationSessionId(operator.impersonationSessionId());
        } else {
            entity.setOperatorType("SYSTEM");
            entity.setOperatorId(0L);
            entity.setOperatorUsername("system");
            entity.setOperatorDisplayName("系统");
            entity.setImpersonationSessionId(null);
        }
        entity.setAction(action);
        entity.setTargetWorkspaceId(targetWorkspaceId);
        entity.setTargetSiteId(targetSiteId);
        entity.setTargetType(targetType == null ? "" : targetType);
        entity.setTargetId(targetId == null ? "" : targetId);
        String effectiveReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : (operator != null && operator.impersonationReason() != null ? operator.impersonationReason() : "");
        entity.setReason(effectiveReason.length() > 255 ? effectiveReason.substring(0, 255) : effectiveReason);
        entity.setDetailJson(serializeDetail(detail));
        entity.setCreateUserId(operator == null ? 0L : operator.userId());
        entity.setUpdateUserId(operator == null ? 0L : operator.userId());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setIsDeleted(0);
        auditLogMapper.insert(entity);
    }

    /**
     * 仅在当前处于代运营会话时追加代操作留痕（确保全部代运营写操作可追溯到真实人员与目标，Q24）。
     */
    public void recordIfImpersonating(
            AuthPrincipal operator,
            String action,
            Long targetSiteId,
            String targetType,
            String targetId,
            Map<String, Object> detail
    ) {
        if (operator != null && operator.isImpersonating()) {
            record(
                    operator,
                    action,
                    operator.workspaceId(),
                    targetSiteId,
                    targetType,
                    targetId,
                    operator.impersonationReason(),
                    detail
            );
        }
    }

    /**
     * 平台后台分页查询系统操作审计日志，支持按工作空间、动作、操作账号及仅看代运营筛选。
     */
    public AuditLogPageResponse queryLogs(
            Long workspaceId,
            String action,
            String operatorUsername,
            Boolean impersonationOnly,
            int page,
            int pageSize
    ) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        int offset = (safePage - 1) * safeSize;

        Long total = auditLogMapper.selectCount(buildFilter(workspaceId, action, operatorUsername, impersonationOnly));
        List<SystemAuditLog> rows = auditLogMapper.selectList(
                buildFilter(workspaceId, action, operatorUsername, impersonationOnly)
                        .orderByDesc(SystemAuditLog::getCreateTime)
                        .orderByDesc(SystemAuditLog::getId)
                        .last("LIMIT " + safeSize + " OFFSET " + offset)
        );

        AuditLogPageResponse resp = new AuditLogPageResponse();
        resp.setPage(safePage);
        resp.setPageSize(safeSize);
        resp.setTotal(total == null ? 0L : total);
        resp.setItems(rows.stream().map(this::toItem).toList());
        return resp;
    }

    private LambdaQueryWrapper<SystemAuditLog> buildFilter(
            Long workspaceId,
            String action,
            String operatorUsername,
            Boolean impersonationOnly
    ) {
        LambdaQueryWrapper<SystemAuditLog> wrapper = new LambdaQueryWrapper<>();
        if (workspaceId != null) {
            wrapper.eq(SystemAuditLog::getTargetWorkspaceId, workspaceId);
        }
        if (action != null && !action.isBlank()) {
            wrapper.eq(SystemAuditLog::getAction, action.trim());
        }
        if (operatorUsername != null && !operatorUsername.isBlank()) {
            wrapper.eq(SystemAuditLog::getOperatorUsername, operatorUsername.trim());
        }
        if (Boolean.TRUE.equals(impersonationOnly)) {
            wrapper.isNotNull(SystemAuditLog::getImpersonationSessionId);
        }
        return wrapper;
    }

    private AuditLogPageResponse.AuditLogItem toItem(SystemAuditLog entity) {
        AuditLogPageResponse.AuditLogItem item = new AuditLogPageResponse.AuditLogItem();
        item.setId(String.valueOf(entity.getId()));
        item.setOperatorType(entity.getOperatorType());
        item.setOperatorId(String.valueOf(entity.getOperatorId()));
        item.setOperatorUsername(entity.getOperatorUsername());
        item.setOperatorDisplayName(entity.getOperatorDisplayName());
        item.setImpersonationSessionId(
                entity.getImpersonationSessionId() == null ? null : String.valueOf(entity.getImpersonationSessionId())
        );
        item.setAction(entity.getAction());
        item.setTargetWorkspaceId(
                entity.getTargetWorkspaceId() == null ? null : String.valueOf(entity.getTargetWorkspaceId())
        );
        item.setTargetSiteId(entity.getTargetSiteId() == null ? null : String.valueOf(entity.getTargetSiteId()));
        item.setTargetType(entity.getTargetType());
        item.setTargetId(entity.getTargetId());
        item.setReason(entity.getReason());
        item.setDetailJson(entity.getDetailJson());
        item.setCreateTime(entity.getCreateTime());
        return item;
    }

    private String serializeDetail(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            log.warn("序列化审计日志详情失败", ex);
            return null;
        }
    }
}
