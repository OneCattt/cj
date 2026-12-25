package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.EnterpriseOnboardingResponse;
import com.cj.cms.dto.ImpersonationSessionResponse;
import com.cj.cms.dto.PlatformSiteItemResponse;
import com.cj.cms.dto.StartImpersonationRequest;
import com.cj.cms.dto.UpdateAccountStatusRequest;
import com.cj.cms.dto.UpdateWorkspaceQuotasRequest;
import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.ImpersonationSession;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.EnterpriseAccountMapper;
import com.cj.cms.mapper.ImpersonationSessionMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.security.JwtTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 平台管理后台核心治理服务：
 * 1. 工作空间资源额度调整（扩额/降额保留旧站）与全平台站点归属查询（Issue #8 · Q22、Q25、Q55）；
 * 2. 外贸企业账号启停（不连带停服站点）与操作审计留痕（Issue #9 · Q22、Q23）；
 * 3. 有审计的代运营授权会话管理（登记原因、独立隐私权限、切换企业不继承授权，Issue #10 · Q24）。
 */
@Service
public class PlatformGovernanceService {

    private static final Logger log = LoggerFactory.getLogger(PlatformGovernanceService.class);
    private static final long IMPERSONATION_TTL_SECONDS = 7200L;
    private static final String SESSION_ACTIVE = "ACTIVE";
    private static final String SESSION_ENDED = "ENDED";

    private final WorkspaceMapper workspaceMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;
    private final SiteMapper siteMapper;
    private final ImpersonationSessionMapper impersonationSessionMapper;
    private final SystemAuditLogService auditLogService;
    private final JwtTokenService jwtTokenService;
    private final TransactionTemplate transactionTemplate;

    public PlatformGovernanceService(
            WorkspaceMapper workspaceMapper,
            EnterpriseAccountMapper enterpriseAccountMapper,
            SiteMapper siteMapper,
            ImpersonationSessionMapper impersonationSessionMapper,
            SystemAuditLogService auditLogService,
            JwtTokenService jwtTokenService,
            TransactionTemplate transactionTemplate
    ) {
        this.workspaceMapper = workspaceMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
        this.siteMapper = siteMapper;
        this.impersonationSessionMapper = impersonationSessionMapper;
        this.auditLogService = auditLogService;
        this.jwtTokenService = jwtTokenService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 调整工作空间资源额度（如扩至两站、降回一站）。
     * 降额仅阻止后续超额新建，绝不删除已有站点或既有数据（Q25、Q55）。
     */
    public EnterpriseOnboardingResponse updateWorkspaceQuotas(
            Long workspaceId,
            UpdateWorkspaceQuotasRequest request,
            AuthPrincipal operator
    ) {
        return transactionTemplate.execute(status -> {
            Workspace workspace = workspaceMapper.selectByIdForUpdate(workspaceId);
            if (workspace == null) {
                throw BusinessException.notFound("工作空间不存在");
            }

            Map<String, Object> before = new LinkedHashMap<>();
            before.put("maxSites", workspace.getMaxSites());
            before.put("maxStorageBytes", workspace.getMaxStorageBytes());
            before.put("maxDomainsPerSite", workspace.getMaxDomainsPerSite());
            before.put("maxLanguagesPerSite", workspace.getMaxLanguagesPerSite());

            if (request.getMaxSites() != null) {
                workspace.setMaxSites(request.getMaxSites());
            }
            if (request.getMaxStorageBytes() != null) {
                workspace.setMaxStorageBytes(request.getMaxStorageBytes());
            }
            if (request.getMaxDomainsPerSite() != null) {
                workspace.setMaxDomainsPerSite(request.getMaxDomainsPerSite());
            }
            if (request.getMaxLanguagesPerSite() != null) {
                workspace.setMaxLanguagesPerSite(request.getMaxLanguagesPerSite());
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            workspace.setUpdateUserId(operator.userId());
            workspace.setUpdateTime(now);
            workspaceMapper.updateById(workspace);

            Map<String, Object> after = new LinkedHashMap<>();
            after.put("maxSites", workspace.getMaxSites());
            after.put("maxStorageBytes", workspace.getMaxStorageBytes());
            after.put("maxDomainsPerSite", workspace.getMaxDomainsPerSite());
            after.put("maxLanguagesPerSite", workspace.getMaxLanguagesPerSite());

            auditLogService.record(
                    operator,
                    "WORKSPACE_QUOTA_UPDATE",
                    workspace.getId(),
                    null,
                    "WORKSPACE",
                    String.valueOf(workspace.getId()),
                    request.getReason(),
                    Map.of("before", before, "after", after)
            );

            EnterpriseAccount account = enterpriseAccountMapper.selectOne(
                    new LambdaQueryWrapper<EnterpriseAccount>()
                            .eq(EnterpriseAccount::getWorkspaceId, workspace.getId())
                            .orderByAsc(EnterpriseAccount::getId)
                            .last("LIMIT 1")
            );
            long siteCount = countSites(workspace.getId());
            log.info("平台调整工作空间额度: operator={}, workspaceId={}, before={}, after={}",
                    operator.username(), workspace.getId(), before, after);
            return buildEnterpriseView(account, workspace, siteCount);
        });
    }

    /**
     * 平台视角查看全平台或指定工作空间下的全部站点及其企业归属（Issue #8 · Q22）。
     */
    public List<PlatformSiteItemResponse> listPlatformSites(Long workspaceId) {
        LambdaQueryWrapper<Site> wrapper = new LambdaQueryWrapper<Site>()
                .orderByDesc(Site::getCreateTime)
                .orderByDesc(Site::getId);
        if (workspaceId != null) {
            wrapper.eq(Site::getWorkspaceId, workspaceId);
        }
        List<Site> sites = siteMapper.selectList(wrapper);
        if (sites.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> wsIds = sites.stream().map(Site::getWorkspaceId).distinct().toList();
        Map<Long, Workspace> wsMap = workspaceMapper.selectBatchIds(wsIds).stream()
                .collect(Collectors.toMap(Workspace::getId, Function.identity()));

        return sites.stream().map(site -> {
            Workspace ws = wsMap.get(site.getWorkspaceId());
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
        }).toList();
    }

    /**
     * 停用或重新启用外贸企业登录账号：仅修改账号状态，绝不连带改变名下任何站点的对外服务状态（Issue #9 · Q23）。
     */
    public EnterpriseOnboardingResponse updateAccountStatus(
            Long accountId,
            UpdateAccountStatusRequest request,
            AuthPrincipal operator
    ) {
        String targetStatus = request.getStatus().trim();
        return transactionTemplate.execute(status -> {
            EnterpriseAccount account = enterpriseAccountMapper.selectById(accountId);
            if (account == null) {
                throw BusinessException.notFound("外贸企业账号不存在");
            }
            Workspace workspace = workspaceMapper.selectById(account.getWorkspaceId());
            if (workspace == null) {
                throw BusinessException.notFound("所属工作空间不存在");
            }

            String previousStatus = account.getStatus();
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            account.setStatus(targetStatus);
            account.setUpdateUserId(operator.userId());
            account.setUpdateTime(now);
            enterpriseAccountMapper.updateById(account);

            String action = "DISABLED".equals(targetStatus) ? "ACCOUNT_DISABLE" : "ACCOUNT_ENABLE";
            auditLogService.record(
                    operator,
                    action,
                    workspace.getId(),
                    null,
                    "ENTERPRISE_ACCOUNT",
                    String.valueOf(account.getId()),
                    request.getReason(),
                    Map.of(
                            "username", account.getUsername(),
                            "previousStatus", previousStatus,
                            "currentStatus", targetStatus
                    )
            );

            log.info("平台变更企业账号状态: operator={}, accountId={}, username={}, {} -> {}",
                    operator.username(), account.getId(), account.getUsername(), previousStatus, targetStatus);
            return buildEnterpriseView(account, workspace, countSites(workspace.getId()));
        });
    }

    /**
     * 平台管理员登记原因后进入指定企业代运营会话（Issue #10 · Q24）。
     * 每次开启新代运营会话时自动结束该管理员之前所有生效中的会话，确保切换企业时旧会话与旧隐私权限立即作废、绝不沿用。
     */
    public ImpersonationSessionResponse startImpersonation(
            StartImpersonationRequest request,
            AuthPrincipal operator
    ) {
        String reason = request.getReason().trim();
        return transactionTemplate.execute(status -> {
            Workspace targetWorkspace = workspaceMapper.selectById(request.getWorkspaceId());
            if (targetWorkspace == null) {
                throw BusinessException.notFound("目标企业工作空间不存在");
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            // 1. 立即结束该管理员先前所有未结束的代运营会话（切换企业彻底阻断授权沿用）
            List<ImpersonationSession> previousActives = impersonationSessionMapper.selectList(
                    new LambdaQueryWrapper<ImpersonationSession>()
                            .eq(ImpersonationSession::getAdminId, operator.userId())
                            .eq(ImpersonationSession::getStatus, SESSION_ACTIVE)
            );
            for (ImpersonationSession prev : previousActives) {
                prev.setStatus(SESSION_ENDED);
                prev.setEndedAt(now);
                prev.setUpdateUserId(operator.userId());
                prev.setUpdateTime(now);
                impersonationSessionMapper.updateById(prev);
                auditLogService.record(
                        operator,
                        "IMPERSONATION_END",
                        prev.getTargetWorkspaceId(),
                        null,
                        "IMPERSONATION_SESSION",
                        String.valueOf(prev.getId()),
                        "切换代运营目标企业自动结束旧会话",
                        Map.of("previousEnterprise", prev.getTargetEnterpriseName())
                );
            }

            // 2. 创建新的单企业绑定代运营会话（隐私权限严格按本次请求独立授予）
            ImpersonationSession session = new ImpersonationSession();
            session.setAdminId(operator.userId());
            session.setAdminUsername(operator.username());
            session.setAdminDisplayName(operator.displayName());
            session.setTargetWorkspaceId(targetWorkspace.getId());
            session.setTargetEnterpriseName(targetWorkspace.getEnterpriseName());
            session.setReason(reason);
            session.setAllowPrivacyAccess(request.isAllowPrivacyAccess() ? 1 : 0);
            session.setStatus(SESSION_ACTIVE);
            session.setStartedAt(now);
            session.setExpiresAt(now.plusSeconds(IMPERSONATION_TTL_SECONDS));
            session.setCreateUserId(operator.userId());
            session.setUpdateUserId(operator.userId());
            session.setCreateTime(now);
            session.setUpdateTime(now);
            session.setIsDeleted(0);
            impersonationSessionMapper.insert(session);

            auditLogService.record(
                    new AuthPrincipal(
                            operator.userId(),
                            operator.username(),
                            operator.displayName(),
                            AuthPrincipal.ROLE_ENTERPRISE_USER,
                            targetWorkspace.getId(),
                            session.getId(),
                            request.isAllowPrivacyAccess(),
                            reason
                    ),
                    "IMPERSONATION_START",
                    targetWorkspace.getId(),
                    null,
                    "IMPERSONATION_SESSION",
                    String.valueOf(session.getId()),
                    reason,
                    Map.of(
                            "targetEnterpriseName", targetWorkspace.getEnterpriseName(),
                            "allowPrivacyAccess", request.isAllowPrivacyAccess()
                    )
            );

            AuthPrincipal impersonationPrincipal = new AuthPrincipal(
                    operator.userId(),
                    operator.username(),
                    operator.displayName(),
                    AuthPrincipal.ROLE_ENTERPRISE_USER,
                    targetWorkspace.getId(),
                    session.getId(),
                    request.isAllowPrivacyAccess(),
                    reason
            );
            String token = jwtTokenService.generateTokenWithTtl(impersonationPrincipal, IMPERSONATION_TTL_SECONDS);

            log.info("开启代运营会话: admin={}, sessionId={}, targetWorkspaceId={}, allowPrivacyAccess={}, reason={}",
                    operator.username(), session.getId(), targetWorkspace.getId(), request.isAllowPrivacyAccess(), reason);
            return toSessionResponse(session, token);
        });
    }

    /**
     * 结束指定代运营会话（可由平台管理员或代运营会话自身调用）。
     */
    public ImpersonationSessionResponse endImpersonation(Long sessionId, AuthPrincipal operator) {
        return transactionTemplate.execute(status -> {
            ImpersonationSession session = impersonationSessionMapper.selectById(sessionId);
            if (session == null) {
                throw BusinessException.notFound("代运营会话不存在");
            }
            if (operator.isImpersonating() && !session.getId().equals(operator.impersonationSessionId())) {
                throw BusinessException.forbidden("无权结束其他代运营会话");
            }
            if (SESSION_ACTIVE.equals(session.getStatus())) {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                session.setStatus(SESSION_ENDED);
                session.setEndedAt(now);
                session.setUpdateUserId(operator.userId());
                session.setUpdateTime(now);
                impersonationSessionMapper.updateById(session);

                auditLogService.record(
                        operator,
                        "IMPERSONATION_END",
                        session.getTargetWorkspaceId(),
                        null,
                        "IMPERSONATION_SESSION",
                        String.valueOf(session.getId()),
                        "主动结束代运营会话",
                        Map.of("targetEnterpriseName", session.getTargetEnterpriseName())
                );
            }
            return toSessionResponse(session, null);
        });
    }

    /**
     * 查询平台代运营会话记录列表（按开始时间倒序）。
     */
    public List<ImpersonationSessionResponse> listImpersonationSessions(Long workspaceId) {
        LambdaQueryWrapper<ImpersonationSession> wrapper = new LambdaQueryWrapper<ImpersonationSession>()
                .orderByDesc(ImpersonationSession::getStartedAt)
                .orderByDesc(ImpersonationSession::getId)
                .last("LIMIT 100");
        if (workspaceId != null) {
            wrapper.eq(ImpersonationSession::getTargetWorkspaceId, workspaceId);
        }
        return impersonationSessionMapper.selectList(wrapper).stream()
                .map(item -> toSessionResponse(item, null))
                .toList();
    }

    private long countSites(Long workspaceId) {
        Long count = siteMapper.selectCount(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getWorkspaceId, workspaceId)
                        .eq(Site::getInRecycleBin, 0)
        );
        return count == null ? 0L : count;
    }

    private EnterpriseOnboardingResponse buildEnterpriseView(
            EnterpriseAccount account,
            Workspace workspace,
            long siteCount
    ) {
        EnterpriseOnboardingResponse resp = new EnterpriseOnboardingResponse();
        if (account != null) {
            resp.setAccountId(String.valueOf(account.getId()));
            resp.setUsername(account.getUsername());
            resp.setDisplayName(account.getDisplayName());
            resp.setAccountStatus(account.getStatus());
            resp.setCreateTime(account.getCreateTime());
        }
        resp.setWorkspaceId(String.valueOf(workspace.getId()));
        resp.setWorkspaceCode(workspace.getCode());
        resp.setEnterpriseName(workspace.getEnterpriseName());
        resp.setSiteCount((int) siteCount);
        resp.setMaxSites(workspace.getMaxSites());
        resp.setMaxStorageBytes(workspace.getMaxStorageBytes());
        resp.setMaxDomainsPerSite(workspace.getMaxDomainsPerSite());
        resp.setMaxLanguagesPerSite(workspace.getMaxLanguagesPerSite());
        resp.setAiCreditBalance(workspace.getAiCreditBalance());
        resp.setAiCreditReserved(workspace.getAiCreditReserved());
        resp.setNewlyCreated(false);
        return resp;
    }

    private ImpersonationSessionResponse toSessionResponse(ImpersonationSession session, String accessToken) {
        ImpersonationSessionResponse resp = new ImpersonationSessionResponse();
        resp.setSessionId(String.valueOf(session.getId()));
        resp.setAdminId(String.valueOf(session.getAdminId()));
        resp.setAdminUsername(session.getAdminUsername());
        resp.setAdminDisplayName(session.getAdminDisplayName());
        resp.setTargetWorkspaceId(String.valueOf(session.getTargetWorkspaceId()));
        resp.setTargetEnterpriseName(session.getTargetEnterpriseName());
        resp.setReason(session.getReason());
        resp.setAllowPrivacyAccess(session.getAllowPrivacyAccess() != null && session.getAllowPrivacyAccess() == 1);
        resp.setStatus(session.getStatus());
        resp.setStartedAt(session.getStartedAt());
        resp.setExpiresAt(session.getExpiresAt());
        resp.setEndedAt(session.getEndedAt());
        resp.setAccessToken(accessToken);
        return resp;
    }
}
