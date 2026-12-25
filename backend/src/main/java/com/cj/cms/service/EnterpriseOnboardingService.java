package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.CreateEnterpriseRequest;
import com.cj.cms.dto.EnterpriseOnboardingResponse;
import com.cj.cms.dto.SiteSummaryResponse;
import com.cj.cms.dto.WorkspaceDashboardResponse;
import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.Workspace;
import com.cj.cms.entity.WorkspaceCreditLedger;
import com.cj.cms.mapper.EnterpriseAccountMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.WorkspaceCreditLedgerMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 平台开户与工作空间管理服务。
 * 负责创建外贸企业账号、独立工作空间及首次 1,000 AI 积分幂等发放（Q4、Q48、Q53）。
 */
@Service
public class EnterpriseOnboardingService {

    private static final Logger log = LoggerFactory.getLogger(EnterpriseOnboardingService.class);
    private static final String INITIAL_GRANT_TYPE = "INITIAL_GRANT";

    private final WorkspaceMapper workspaceMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;
    private final WorkspaceCreditLedgerMapper creditLedgerMapper;
    private final SiteMapper siteMapper;
    private final WorkspaceSiteService workspaceSiteService;
    private final SystemAuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;

    public EnterpriseOnboardingService(
            WorkspaceMapper workspaceMapper,
            EnterpriseAccountMapper enterpriseAccountMapper,
            WorkspaceCreditLedgerMapper creditLedgerMapper,
            SiteMapper siteMapper,
            WorkspaceSiteService workspaceSiteService,
            SystemAuditLogService auditLogService,
            PasswordEncoder passwordEncoder,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate
    ) {
        this.workspaceMapper = workspaceMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
        this.creditLedgerMapper = creditLedgerMapper;
        this.siteMapper = siteMapper;
        this.workspaceSiteService = workspaceSiteService;
        this.auditLogService = auditLogService;
        this.passwordEncoder = passwordEncoder;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 平台管理员为外贸企业开户：创建独立工作空间、外贸企业账号并一次性发放初始 1,000 AI 积分。
     * 重复提交相同 requestKey 或相同登录账号+企业名称时幂等返回已有结果，绝不重复赠分。
     */
    public EnterpriseOnboardingResponse createEnterprise(CreateEnterpriseRequest request, AuthPrincipal operator) {
        String enterpriseName = request.getEnterpriseName().trim();
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);
        String displayName = (request.getDisplayName() == null || request.getDisplayName().isBlank())
                ? enterpriseName
                : request.getDisplayName().trim();
        String requestKey = (request.getRequestKey() == null || request.getRequestKey().isBlank())
                ? null
                : request.getRequestKey().trim();

        // 1. 优先按幂等键或用户名做前置防重检查
        EnterpriseOnboardingResponse existing = findExistingForRetry(requestKey, username, enterpriseName);
        if (existing != null) {
            return existing;
        }

        // 2. 在事务内原子写入工作空间、账号与初始积分流水
        try {
            return transactionTemplate.execute(status -> doCreateEnterprise(
                    enterpriseName, username, displayName, request.getPassword(), requestKey, operator
            ));
        } catch (DataIntegrityViolationException ex) {
            // 并发重试撞唯一索引时，事务已回滚，重新查询并返回幂等结果或冲突提示
            log.info("并发开户触发唯一约束，尝试幂等回查: username={}, requestKey={}", username, requestKey);
            EnterpriseOnboardingResponse retryFound = findExistingForRetry(requestKey, username, enterpriseName);
            if (retryFound != null) {
                return retryFound;
            }
            throw BusinessException.conflict("该登录账号已存在，请更换账号");
        }
    }

    /**
     * 查询平台下全部已开户的外贸企业与工作空间列表（按创建时间倒序）。
     */
    public List<EnterpriseOnboardingResponse> listEnterprises() {
        List<EnterpriseAccount> accounts = enterpriseAccountMapper.selectList(
                new LambdaQueryWrapper<EnterpriseAccount>()
                        .orderByDesc(EnterpriseAccount::getCreateTime)
        );
        if (accounts.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> workspaceIds = accounts.stream()
                .map(EnterpriseAccount::getWorkspaceId)
                .distinct()
                .toList();
        Map<Long, Workspace> workspaceMap = workspaceMapper.selectBatchIds(workspaceIds).stream()
                .collect(Collectors.toMap(Workspace::getId, Function.identity()));
        Map<Long, Long> siteCountMap = siteMapper.selectList(
                        new LambdaQueryWrapper<Site>()
                                .in(Site::getWorkspaceId, workspaceIds)
                                .eq(Site::getInRecycleBin, 0)
                ).stream()
                .collect(Collectors.groupingBy(Site::getWorkspaceId, Collectors.counting()));
        return accounts.stream()
                .map(account -> {
                    Workspace workspace = workspaceMap.get(account.getWorkspaceId());
                    if (workspace == null) return null;
                    int siteCount = siteCountMap.getOrDefault(workspace.getId(), 0L).intValue();
                    return toOnboardingResponse(account, workspace, siteCount, false);
                })
                .filter(item -> item != null)
                .toList();
    }

    /**
     * 获取当前登录外贸企业的独立工作台概览。
     * 工作空间 ID 严格来自服务端已验证的 AuthPrincipal，不接收客户端传参（Q48）。
     */
    public WorkspaceDashboardResponse getWorkspaceDashboard(AuthPrincipal principal) {
        if (principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        Workspace workspace = workspaceMapper.selectById(principal.workspaceId());
        if (workspace == null) {
            throw BusinessException.notFound("工作空间不存在");
        }
        List<WorkspaceCreditLedger> ledgers = creditLedgerMapper.selectList(
                new LambdaQueryWrapper<WorkspaceCreditLedger>()
                        .eq(WorkspaceCreditLedger::getWorkspaceId, workspace.getId())
                        .orderByDesc(WorkspaceCreditLedger::getCreateTime)
                        .last("LIMIT 20")
        );

        List<SiteSummaryResponse> sites = workspaceSiteService.listSites(workspace.getId());

        WorkspaceDashboardResponse response = new WorkspaceDashboardResponse();
        response.setWorkspaceId(String.valueOf(workspace.getId()));
        response.setWorkspaceCode(workspace.getCode());
        response.setEnterpriseName(workspace.getEnterpriseName());
        response.setUsername(principal.username());
        response.setDisplayName(principal.displayName());
        response.setSiteCount(sites.size());
        response.setMaxSites(workspace.getMaxSites());
        response.setUsedStorageBytes(workspace.getUsedStorageBytes());
        response.setMaxStorageBytes(workspace.getMaxStorageBytes());
        response.setMaxDomainsPerSite(workspace.getMaxDomainsPerSite());
        response.setMaxLanguagesPerSite(workspace.getMaxLanguagesPerSite());
        response.setAiCreditBalance(workspace.getAiCreditBalance());
        response.setAiCreditReserved(workspace.getAiCreditReserved());
        response.setSites(sites);
        response.setRecentCreditLedgers(ledgers.stream().map(this::toLedgerItem).toList());
        if (principal.isImpersonating()) {
            WorkspaceDashboardResponse.ImpersonationContext ctx = new WorkspaceDashboardResponse.ImpersonationContext();
            ctx.setSessionId(String.valueOf(principal.impersonationSessionId()));
            ctx.setAdminUsername(principal.username());
            ctx.setAdminDisplayName(principal.displayName());
            ctx.setReason(principal.impersonationReason());
            ctx.setAllowPrivacyAccess(principal.canAccessPrivacyData());
            response.setImpersonation(ctx);
        }
        return response;
    }

    private EnterpriseOnboardingResponse findExistingForRetry(String requestKey, String username, String enterpriseName) {
        if (requestKey != null) {
            EnterpriseAccount byKey = enterpriseAccountMapper.selectOne(
                    new LambdaQueryWrapper<EnterpriseAccount>()
                            .eq(EnterpriseAccount::getOnboardingRequestKey, requestKey)
                            .last("LIMIT 1")
            );
            if (byKey != null) {
                Workspace ws = workspaceMapper.selectById(byKey.getWorkspaceId());
                if (ws != null) {
                    return toOnboardingResponse(byKey, ws, countWorkspaceSites(ws.getId()), false);
                }
            }
        }
        EnterpriseAccount byUsername = enterpriseAccountMapper.selectOne(
                new LambdaQueryWrapper<EnterpriseAccount>()
                        .eq(EnterpriseAccount::getUsername, username)
                        .last("LIMIT 1")
        );
        if (byUsername != null) {
            Workspace ws = workspaceMapper.selectById(byUsername.getWorkspaceId());
            if (ws != null) {
                boolean sameEnterprise = ws.getEnterpriseName().equals(enterpriseName);
                boolean sameKey = requestKey != null && requestKey.equals(byUsername.getOnboardingRequestKey());
                if (sameKey || (requestKey == null && sameEnterprise)) {
                    return toOnboardingResponse(byUsername, ws, countWorkspaceSites(ws.getId()), false);
                }
            }
            throw BusinessException.conflict("该登录账号已存在，请更换账号");
        }
        return null;
    }

    private EnterpriseOnboardingResponse doCreateEnterprise(
            String enterpriseName,
            String username,
            String displayName,
            String rawPassword,
            String requestKey,
            AuthPrincipal operator
    ) {
        Long operatorId = operator.userId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CjProperties.WorkspaceDefaults defaults = cjProperties.getWorkspaceDefaults();
        long initialCredits = defaults.getInitialAiCredits();

        Workspace workspace = new Workspace();
        workspace.setEnterpriseName(enterpriseName);
        workspace.setCode("ws_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        workspace.setMaxSites(defaults.getMaxSites());
        workspace.setMaxStorageBytes(defaults.getMaxStorageBytes());
        workspace.setUsedStorageBytes(0L);
        workspace.setMaxDomainsPerSite(defaults.getMaxDomainsPerSite());
        workspace.setMaxLanguagesPerSite(defaults.getMaxLanguagesPerSite());
        workspace.setAiCreditBalance(initialCredits);
        workspace.setAiCreditReserved(0L);
        workspace.setStatus("ACTIVE");
        workspace.setCreateUserId(operatorId);
        workspace.setUpdateUserId(operatorId);
        workspace.setCreateTime(now);
        workspace.setUpdateTime(now);
        workspace.setIsDeleted(0);
        workspaceMapper.insert(workspace);

        EnterpriseAccount account = new EnterpriseAccount();
        account.setWorkspaceId(workspace.getId());
        account.setUsername(username);
        account.setDisplayName(displayName);
        account.setPasswordHash(passwordEncoder.encode(rawPassword));
        account.setStatus("ACTIVE");
        account.setOnboardingRequestKey(requestKey);
        account.setCreateUserId(operatorId);
        account.setUpdateUserId(operatorId);
        account.setCreateTime(now);
        account.setUpdateTime(now);
        account.setIsDeleted(0);
        enterpriseAccountMapper.insert(account);

        // 通过 (workspace_id, idempotency_key, is_deleted) 唯一索引保证初始积分仅发放一次
        WorkspaceCreditLedger ledger = new WorkspaceCreditLedger();
        ledger.setWorkspaceId(workspace.getId());
        ledger.setChangeType(INITIAL_GRANT_TYPE);
        ledger.setDeltaCredits(initialCredits);
        ledger.setBalanceBefore(0L);
        ledger.setBalanceAfter(initialCredits);
        ledger.setIdempotencyKey(INITIAL_GRANT_TYPE + ":" + workspace.getId());
        ledger.setOperatorType(AuthPrincipal.ROLE_PLATFORM_ADMIN);
        ledger.setOperatorId(operatorId);
        ledger.setRemark("新外贸企业开户首次赠送 AI 积分");
        ledger.setCreateUserId(operatorId);
        ledger.setUpdateUserId(operatorId);
        ledger.setCreateTime(now);
        ledger.setUpdateTime(now);
        ledger.setIsDeleted(0);
        creditLedgerMapper.insert(ledger);

        auditLogService.record(
                operator,
                "ENTERPRISE_CREATE",
                workspace.getId(),
                null,
                "ENTERPRISE_ACCOUNT",
                String.valueOf(account.getId()),
                "平台开户",
                Map.of(
                        "enterpriseName", enterpriseName,
                        "username", username,
                        "initialCredits", initialCredits
                )
        );

        log.info("平台开户成功: workspaceId={}, accountId={}, username={}, initialCredits={}",
                workspace.getId(), account.getId(), username, initialCredits);
        return toOnboardingResponse(account, workspace, 0, true);
    }

    private int countWorkspaceSites(Long workspaceId) {
        Long count = siteMapper.selectCount(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getWorkspaceId, workspaceId)
                        .eq(Site::getInRecycleBin, 0)
        );
        return count == null ? 0 : count.intValue();
    }

    private EnterpriseOnboardingResponse toOnboardingResponse(
            EnterpriseAccount account,
            Workspace workspace,
            int siteCount,
            boolean newlyCreated
    ) {
        EnterpriseOnboardingResponse resp = new EnterpriseOnboardingResponse();
        resp.setAccountId(String.valueOf(account.getId()));
        resp.setWorkspaceId(String.valueOf(workspace.getId()));
        resp.setWorkspaceCode(workspace.getCode());
        resp.setEnterpriseName(workspace.getEnterpriseName());
        resp.setUsername(account.getUsername());
        resp.setDisplayName(account.getDisplayName());
        resp.setAccountStatus(account.getStatus());
        resp.setSiteCount(siteCount);
        resp.setMaxSites(workspace.getMaxSites());
        resp.setMaxStorageBytes(workspace.getMaxStorageBytes());
        resp.setMaxDomainsPerSite(workspace.getMaxDomainsPerSite());
        resp.setMaxLanguagesPerSite(workspace.getMaxLanguagesPerSite());
        resp.setAiCreditBalance(workspace.getAiCreditBalance());
        resp.setAiCreditReserved(workspace.getAiCreditReserved());
        resp.setNewlyCreated(newlyCreated);
        resp.setCreateTime(account.getCreateTime());
        return resp;
    }

    private WorkspaceDashboardResponse.CreditLedgerItem toLedgerItem(WorkspaceCreditLedger ledger) {
        WorkspaceDashboardResponse.CreditLedgerItem item = new WorkspaceDashboardResponse.CreditLedgerItem();
        item.setId(String.valueOf(ledger.getId()));
        item.setChangeType(ledger.getChangeType());
        item.setDeltaCredits(ledger.getDeltaCredits());
        item.setBalanceAfter(ledger.getBalanceAfter());
        item.setRemark(ledger.getRemark());
        item.setCreateTime(ledger.getCreateTime());
        return item;
    }
}
