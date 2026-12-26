package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.AdjustWorkspaceCreditsRequest;
import com.cj.cms.dto.CreditLedgerPageResponse;
import com.cj.cms.entity.Workspace;
import com.cj.cms.entity.WorkspaceCreditLedger;
import com.cj.cms.mapper.WorkspaceCreditLedgerMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 工作空间共享 AI 积分账本服务（Issue #51 · Q13、Q22、Q53、Q60）。
 * 通过工作空间行锁（FOR UPDATE）与幂等键实现并发安全的预占/结算/释放及平台充值调整，并支持分页查询与全量 Excel 导出。
 */
@Service
public class WorkspaceCreditService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceCreditService.class);
    private static final DateTimeFormatter EXCEL_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceCreditLedgerMapper ledgerMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;

    public WorkspaceCreditService(
            WorkspaceMapper workspaceMapper,
            WorkspaceCreditLedgerMapper ledgerMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate
    ) {
        this.workspaceMapper = workspaceMapper;
        this.ledgerMapper = ledgerMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 平台管理员为工作空间充值或调整 AI 积分（严格幂等，记录调整前后余额与操作人审计，#51）。
     */
    public CreditLedgerPageResponse.LedgerItem adjustWorkspaceCredits(
            Long workspaceId,
            AdjustWorkspaceCreditsRequest request,
            AuthPrincipal admin
    ) {
        String changeType = request.getChangeType().trim().toUpperCase(Locale.ROOT);
        if (!"ADMIN_RECHARGE".equals(changeType) && !"ADMIN_ADJUST".equals(changeType)) {
            throw BusinessException.badRequest("变动类型仅支持 ADMIN_RECHARGE 或 ADMIN_ADJUST");
        }
        long delta = request.getDeltaCredits();
        if ("ADMIN_RECHARGE".equals(changeType) && delta <= 0) {
            throw BusinessException.badRequest("充值积分数必须大于 0");
        }
        if (delta == 0) {
            throw BusinessException.badRequest("调整积分数不能为 0");
        }
        String idemKey = request.getRequestKey().trim();
        String remark = request.getRemark().trim();

        return transactionTemplate.execute(status -> {
            Workspace ws = workspaceMapper.selectByIdForUpdate(workspaceId);
            if (ws == null) {
                throw BusinessException.notFound("工作空间不存在");
            }

            // 幂等检查：相同 requestKey 重复提交直接返回原记录，绝不重复入账
            WorkspaceCreditLedger existing = ledgerMapper.selectOne(
                    new LambdaQueryWrapper<WorkspaceCreditLedger>()
                            .eq(WorkspaceCreditLedger::getWorkspaceId, workspaceId)
                            .eq(WorkspaceCreditLedger::getIdempotencyKey, idemKey)
                            .last("LIMIT 1")
            );
            if (existing != null) {
                return toItem(existing, false);
            }

            long before = ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance();
            long after = before + delta;
            if (after < 0) {
                throw BusinessException.conflict("可用积分余额不足，无法扣减（当前可用 " + before + "，扣减 " + Math.abs(delta) + "）");
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            ws.setAiCreditBalance(after);
            ws.setUpdateUserId(admin.userId());
            ws.setUpdateTime(now);
            workspaceMapper.updateById(ws);

            WorkspaceCreditLedger ledger = new WorkspaceCreditLedger();
            ledger.setWorkspaceId(workspaceId);
            ledger.setChangeType(changeType);
            ledger.setDeltaCredits(delta);
            ledger.setBalanceBefore(before);
            ledger.setBalanceAfter(after);
            ledger.setIdempotencyKey(idemKey);
            ledger.setOperatorType("PLATFORM_ADMIN");
            ledger.setOperatorId(admin.userId());
            ledger.setRemark(remark);
            ledger.setCreateUserId(admin.userId());
            ledger.setUpdateUserId(admin.userId());
            ledger.setCreateTime(now);
            ledger.setUpdateTime(now);
            ledger.setIsDeleted(0);
            ledgerMapper.insert(ledger);

            log.info("平台积分调整成功: workspaceId={}, type={}, delta={}, before={}, after={}, operator={}",
                    workspaceId, changeType, delta, before, after, admin.username());
            auditLogService.record(
                    admin, "WORKSPACE_CREDIT_" + changeType, workspaceId, null, "WORKSPACE",
                    String.valueOf(workspaceId), remark,
                    Map.of("changeType", changeType, "deltaCredits", delta, "balanceBefore", before, "balanceAfter", after, "requestKey", idemKey)
            );
            return toItem(ledger, true);
        });
    }

    /**
     * 并发安全预占积分（使用 workspace 行锁，两站同时抢占最后一份积分仅允许成功一次，#51、#53）。
     */
    public WorkspaceCreditLedger reserveCredits(
            Long workspaceId,
            Long siteId,
            Long taskId,
            long amount,
            String idempotencyKey,
            String remark,
            AuthPrincipal operator
    ) {
        if (amount <= 0) {
            throw BusinessException.badRequest("预占积分数必须大于 0");
        }
        return transactionTemplate.execute(status -> {
            Workspace ws = workspaceMapper.selectByIdForUpdate(workspaceId);
            if (ws == null) {
                throw BusinessException.notFound("工作空间不存在");
            }

            WorkspaceCreditLedger existing = ledgerMapper.selectOne(
                    new LambdaQueryWrapper<WorkspaceCreditLedger>()
                            .eq(WorkspaceCreditLedger::getWorkspaceId, workspaceId)
                            .eq(WorkspaceCreditLedger::getIdempotencyKey, idempotencyKey)
                            .last("LIMIT 1")
            );
            if (existing != null) {
                return existing;
            }

            long before = ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance();
            long reservedBefore = ws.getAiCreditReserved() == null ? 0L : ws.getAiCreditReserved();
            if (before < amount) {
                throw BusinessException.conflict(
                        "可用 AI 积分不足（需要 " + amount + " 积分，当前可用 " + before + " 积分）"
                );
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            long after = before - amount;
            ws.setAiCreditBalance(after);
            ws.setAiCreditReserved(reservedBefore + amount);
            ws.setUpdateUserId(operator == null ? 0L : operator.userId());
            ws.setUpdateTime(now);
            workspaceMapper.updateById(ws);

            WorkspaceCreditLedger ledger = new WorkspaceCreditLedger();
            ledger.setWorkspaceId(workspaceId);
            ledger.setSiteId(siteId);
            ledger.setTaskId(taskId);
            ledger.setChangeType("RESERVE");
            ledger.setDeltaCredits(-amount);
            ledger.setBalanceBefore(before);
            ledger.setBalanceAfter(after);
            ledger.setIdempotencyKey(idempotencyKey);
            ledger.setOperatorType(operator == null ? "SYSTEM" : operator.effectiveOperatorType());
            ledger.setOperatorId(operator == null ? 0L : operator.userId());
            ledger.setRemark(remark);
            ledger.setCreateUserId(operator == null ? 0L : operator.userId());
            ledger.setUpdateUserId(operator == null ? 0L : operator.userId());
            ledger.setCreateTime(now);
            ledger.setUpdateTime(now);
            ledger.setIsDeleted(0);
            ledgerMapper.insert(ledger);
            return ledger;
        });
    }

    /**
     * 原子结算与释放预占积分（支持部分结算 + 部分释放，如 5 语 3 成 2 败仅扣 3 份并释放 2 份，#53、#59、#61）。
     */
    public void settleAndReleaseReserved(
            Long workspaceId,
            Long siteId,
            Long taskId,
            long settleAmount,
            long releaseAmount,
            String baseIdempotencyKey,
            String remark,
            AuthPrincipal operator
    ) {
        if (settleAmount < 0 || releaseAmount < 0 || (settleAmount == 0 && releaseAmount == 0)) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            Workspace ws = workspaceMapper.selectByIdForUpdate(workspaceId);
            if (ws == null) return;

            String settleKey = baseIdempotencyKey + ":settle";
            String releaseKey = baseIdempotencyKey + ":release";
            boolean alreadySettled = settleAmount > 0 && ledgerExists(workspaceId, settleKey);
            boolean alreadyReleased = releaseAmount > 0 && ledgerExists(workspaceId, releaseKey);
            if ((settleAmount == 0 || alreadySettled) && (releaseAmount == 0 || alreadyReleased)) {
                return;
            }

            long actualSettle = alreadySettled ? 0 : settleAmount;
            long actualRelease = alreadyReleased ? 0 : releaseAmount;

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            long bal = ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance();
            long reserved = ws.getAiCreditReserved() == null ? 0L : ws.getAiCreditReserved();
            long nextReserved = Math.max(0L, reserved - actualSettle - actualRelease);
            long nextBal = bal + actualRelease;

            ws.setAiCreditReserved(nextReserved);
            ws.setAiCreditBalance(nextBal);
            ws.setUpdateUserId(operator == null ? 0L : operator.userId());
            ws.setUpdateTime(now);
            workspaceMapper.updateById(ws);

            long opId = operator == null ? 0L : operator.userId();
            String opType = operator == null ? "SYSTEM" : operator.effectiveOperatorType();

            if (actualSettle > 0) {
                WorkspaceCreditLedger l = new WorkspaceCreditLedger();
                l.setWorkspaceId(workspaceId);
                l.setSiteId(siteId);
                l.setTaskId(taskId);
                l.setChangeType("SETTLE");
                l.setDeltaCredits(0L);
                l.setBalanceBefore(bal);
                l.setBalanceAfter(bal);
                l.setIdempotencyKey(settleKey);
                l.setOperatorType(opType);
                l.setOperatorId(opId);
                l.setRemark("结算预占 " + actualSettle + " 积分；" + (remark == null ? "" : remark));
                l.setCreateUserId(opId);
                l.setUpdateUserId(opId);
                l.setCreateTime(now);
                l.setUpdateTime(now);
                l.setIsDeleted(0);
                ledgerMapper.insert(l);
            }

            if (actualRelease > 0) {
                WorkspaceCreditLedger l = new WorkspaceCreditLedger();
                l.setWorkspaceId(workspaceId);
                l.setSiteId(siteId);
                l.setTaskId(taskId);
                l.setChangeType("RELEASE");
                l.setDeltaCredits(actualRelease);
                l.setBalanceBefore(bal);
                l.setBalanceAfter(nextBal);
                l.setIdempotencyKey(releaseKey);
                l.setOperatorType(opType);
                l.setOperatorId(opId);
                l.setRemark("释放预占 " + actualRelease + " 积分；" + (remark == null ? "" : remark));
                l.setCreateUserId(opId);
                l.setUpdateUserId(opId);
                l.setCreateTime(now);
                l.setUpdateTime(now);
                l.setIsDeleted(0);
                ledgerMapper.insert(l);
            }
        });
    }

    /**
     * 分页查询工作空间共享积分对账流水（#51）。
     */
    public CreditLedgerPageResponse listLedgers(
            Long workspaceId,
            String changeType,
            Long siteId,
            int page,
            int pageSize
    ) {
        Workspace ws = workspaceMapper.selectById(workspaceId);
        if (ws == null) {
            throw BusinessException.notFound("工作空间不存在");
        }
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));

        LambdaQueryWrapper<WorkspaceCreditLedger> query = buildLedgerQuery(workspaceId, changeType, siteId);
        List<WorkspaceCreditLedger> all = ledgerMapper.selectList(query);
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());

        CreditLedgerPageResponse resp = new CreditLedgerPageResponse();
        resp.setWorkspaceId(String.valueOf(ws.getId()));
        resp.setAiCreditBalance(ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance());
        resp.setAiCreditReserved(ws.getAiCreditReserved() == null ? 0L : ws.getAiCreditReserved());
        resp.setPage(safePage);
        resp.setPageSize(safeSize);
        resp.setTotal(all.size());
        resp.setItems(all.subList(from, to).stream().map(i -> toItem(i, false)).toList());
        return resp;
    }

    /**
     * 按筛选条件全量导出积分对账流水 Excel（包含未分页加载的全部记录，#51）。
     */
    public byte[] exportLedgersExcel(Long workspaceId, String changeType, Long siteId, String timezone) {
        Workspace ws = workspaceMapper.selectById(workspaceId);
        if (ws == null) {
            throw BusinessException.notFound("工作空间不存在");
        }
        ZoneId zone;
        try {
            zone = (timezone == null || timezone.isBlank()) ? ZoneId.of("Asia/Shanghai") : ZoneId.of(timezone.trim());
        } catch (Exception ex) {
            zone = ZoneId.of("Asia/Shanghai");
        }
        List<WorkspaceCreditLedger> all = ledgerMapper.selectList(buildLedgerQuery(workspaceId, changeType, siteId));

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("AI积分对账流水");
            Row header = sheet.createRow(0);
            String[] cols = {"流水ID", "时间(" + zone.getId() + ")", "变动类型", "可用余额变动", "变动前余额", "变动后余额", "站点ID", "任务ID", "操作人类型", "操作人ID", "幂等键", "备注"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            int rowIdx = 1;
            for (WorkspaceCreditLedger item : all) {
                Row row = sheet.createRow(rowIdx++);
                String timeStr = item.getCreateTime() == null
                        ? ""
                        : item.getCreateTime().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).format(EXCEL_TIME_FMT);
                row.createCell(0).setCellValue(String.valueOf(item.getId()));
                row.createCell(1).setCellValue(timeStr);
                row.createCell(2).setCellValue(item.getChangeType());
                row.createCell(3).setCellValue(item.getDeltaCredits() == null ? 0L : item.getDeltaCredits());
                row.createCell(4).setCellValue(item.getBalanceBefore() == null ? 0L : item.getBalanceBefore());
                row.createCell(5).setCellValue(item.getBalanceAfter() == null ? 0L : item.getBalanceAfter());
                row.createCell(6).setCellValue(item.getSiteId() == null ? "" : String.valueOf(item.getSiteId()));
                row.createCell(7).setCellValue(item.getTaskId() == null ? "" : String.valueOf(item.getTaskId()));
                row.createCell(8).setCellValue(item.getOperatorType() == null ? "" : item.getOperatorType());
                row.createCell(9).setCellValue(item.getOperatorId() == null ? "" : String.valueOf(item.getOperatorId()));
                row.createCell(10).setCellValue(item.getIdempotencyKey() == null ? "" : item.getIdempotencyKey());
                row.createCell(11).setCellValue(item.getRemark() == null ? "" : item.getRemark());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw BusinessException.badRequest("导出积分流水 Excel 失败");
        }
    }

    private boolean ledgerExists(Long workspaceId, String key) {
        Long cnt = ledgerMapper.selectCount(
                new LambdaQueryWrapper<WorkspaceCreditLedger>()
                        .eq(WorkspaceCreditLedger::getWorkspaceId, workspaceId)
                        .eq(WorkspaceCreditLedger::getIdempotencyKey, key)
        );
        return cnt != null && cnt > 0L;
    }

    private LambdaQueryWrapper<WorkspaceCreditLedger> buildLedgerQuery(Long workspaceId, String changeType, Long siteId) {
        LambdaQueryWrapper<WorkspaceCreditLedger> q = new LambdaQueryWrapper<WorkspaceCreditLedger>()
                .eq(WorkspaceCreditLedger::getWorkspaceId, workspaceId);
        if (changeType != null && !changeType.isBlank()) {
            q.eq(WorkspaceCreditLedger::getChangeType, changeType.trim().toUpperCase(Locale.ROOT));
        }
        if (siteId != null) {
            q.eq(WorkspaceCreditLedger::getSiteId, siteId);
        }
        q.orderByDesc(WorkspaceCreditLedger::getCreateTime).orderByDesc(WorkspaceCreditLedger::getId);
        return q;
    }

    private CreditLedgerPageResponse.LedgerItem toItem(WorkspaceCreditLedger entity, boolean newlyCreated) {
        CreditLedgerPageResponse.LedgerItem dto = new CreditLedgerPageResponse.LedgerItem();
        dto.setId(String.valueOf(entity.getId()));
        dto.setChangeType(entity.getChangeType());
        dto.setDeltaCredits(entity.getDeltaCredits() == null ? 0L : entity.getDeltaCredits());
        dto.setBalanceBefore(entity.getBalanceBefore() == null ? 0L : entity.getBalanceBefore());
        dto.setBalanceAfter(entity.getBalanceAfter() == null ? 0L : entity.getBalanceAfter());
        dto.setIdempotencyKey(entity.getIdempotencyKey());
        dto.setOperatorType(entity.getOperatorType());
        dto.setOperatorId(entity.getOperatorId() == null ? "0" : String.valueOf(entity.getOperatorId()));
        dto.setSiteId(entity.getSiteId() == null ? null : String.valueOf(entity.getSiteId()));
        dto.setTaskId(entity.getTaskId() == null ? null : String.valueOf(entity.getTaskId()));
        dto.setRemark(entity.getRemark());
        dto.setNewlyCreated(newlyCreated);
        dto.setCreateTime(entity.getCreateTime());
        return dto;
    }
}
