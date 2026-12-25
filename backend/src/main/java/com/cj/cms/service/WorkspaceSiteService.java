package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.CreateSiteRequest;
import com.cj.cms.dto.SiteDetailResponse;
import com.cj.cms.dto.SiteSummaryResponse;
import com.cj.cms.dto.SiteTemplateResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SiteTemplate;
import com.cj.cms.entity.SiteTemplateVersion;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SiteTemplateMapper;
import com.cj.cms.mapper.SiteTemplateVersionMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 客户工作空间站点管理服务。
 * 负责默认模板建站（生成独立副本）、并发安全站点额度校验、跨工作空间数据隔离及站点重入管理（Q5、Q25、Q48、Q53、Q58、ADR-0005）。
 */
@Service
public class WorkspaceSiteService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceSiteService.class);
    private static final int ERROR_CODE_SITE_QUOTA_EXCEEDED = 40901;

    private final WorkspaceMapper workspaceMapper;
    private final SiteTemplateMapper siteTemplateMapper;
    private final SiteTemplateVersionMapper siteTemplateVersionMapper;
    private final SiteMapper siteMapper;
    private final SitePageMapper sitePageMapper;
    private final WorkspaceNotificationService notificationService;
    private final SystemAuditLogService auditLogService;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceSiteService(
            WorkspaceMapper workspaceMapper,
            SiteTemplateMapper siteTemplateMapper,
            SiteTemplateVersionMapper siteTemplateVersionMapper,
            SiteMapper siteMapper,
            SitePageMapper sitePageMapper,
            WorkspaceNotificationService notificationService,
            SystemAuditLogService auditLogService,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.workspaceMapper = workspaceMapper;
        this.siteTemplateMapper = siteTemplateMapper;
        this.siteTemplateVersionMapper = siteTemplateVersionMapper;
        this.siteMapper = siteMapper;
        this.sitePageMapper = sitePageMapper;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询可用建站模板列表（默认模板排在首位）。
     */
    public List<SiteTemplateResponse> listTemplates() {
        List<SiteTemplate> templates = siteTemplateMapper.selectList(
                new LambdaQueryWrapper<SiteTemplate>()
                        .eq(SiteTemplate::getStatus, "ACTIVE")
                        .orderByDesc(SiteTemplate::getIsDefault)
                        .orderByAsc(SiteTemplate::getId)
        );
        return templates.stream().map(this::toTemplateResponse).toList();
    }

    /**
     * 查询当前工作空间名下的全部常规站点列表（不含回收站，按创建时间倒序）。
     */
    public List<SiteSummaryResponse> listSites(Long workspaceId) {
        return listSitesByRecycleFlag(workspaceId, 0);
    }

    /**
     * 查询当前工作空间回收站中的已逻辑删除站点列表（Q28）。
     */
    public List<SiteSummaryResponse> listRecycledSites(Long workspaceId) {
        return listSitesByRecycleFlag(workspaceId, 1);
    }

    private List<SiteSummaryResponse> listSitesByRecycleFlag(Long workspaceId, int inRecycleBin) {
        if (workspaceId == null) {
            return Collections.emptyList();
        }
        List<Site> sites = siteMapper.selectList(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getWorkspaceId, workspaceId)
                        .eq(Site::getInRecycleBin, inRecycleBin)
                        .orderByDesc(Site::getCreateTime)
                        .orderByDesc(Site::getId)
        );
        if (sites.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> siteIds = sites.stream().map(Site::getId).toList();
        List<SitePage> allPages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .in(SitePage::getSiteId, siteIds)
        );
        Map<Long, Integer> pageCountMap = new HashMap<>();
        for (SitePage page : allPages) {
            pageCountMap.merge(page.getSiteId(), 1, Integer::sum);
        }
        return sites.stream()
                .map(site -> toSiteSummary(site, pageCountMap.getOrDefault(site.getId(), 0), false))
                .toList();
    }

    /**
     * 获取指定站点的管理详情与草稿页面列表，严格校验工作空间归属（Q48）。
     */
    public SiteDetailResponse getSiteDetail(Long siteId, AuthPrincipal principal) {
        if (principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, principal.workspaceId())
                        .eq(Site::getInRecycleBin, 0)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        List<SitePage> pages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getWorkspaceId, principal.workspaceId())
                        .eq(SitePage::getSiteId, site.getId())
                        .orderByAsc(SitePage::getSortOrder)
                        .orderByAsc(SitePage::getId)
        );

        SiteDetailResponse response = new SiteDetailResponse();
        response.setSite(toSiteSummary(site, pages.size(), false));
        response.setThemeConfigJson(site.getThemeConfigJson());
        response.setPages(pages.stream().map(this::toPageSummary).toList());
        return response;
    }

    /**
     * 使用建站模板在当前工作空间创建独立站点。
     * 通过工作空间悲观行锁（SELECT ... FOR UPDATE）确保并发创建时严格遵守 max_sites 上限（Q25、Q53）。
     */
    public SiteSummaryResponse createSite(CreateSiteRequest request, AuthPrincipal principal) {
        if (principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        String siteName = request.getName().trim();
        String templateCode = (request.getTemplateCode() == null || request.getTemplateCode().isBlank())
                ? null
                : request.getTemplateCode().trim();
        String defaultLanguage = (request.getDefaultLanguage() == null || request.getDefaultLanguage().isBlank())
                ? "en"
                : request.getDefaultLanguage().trim();
        String timezone = (request.getTimezone() == null || request.getTimezone().isBlank())
                ? "Asia/Shanghai"
                : request.getTimezone().trim();
        String requestKey = (request.getRequestKey() == null || request.getRequestKey().isBlank())
                ? null
                : request.getRequestKey().trim();

        long[] siteLimitExceeded = { -1L, -1L };
        try {
            return transactionTemplate.execute(status -> {
            // 1. 锁定当前工作空间行，串行化同一工作空间的并发建站请求
            Workspace workspace = workspaceMapper.selectByIdForUpdate(principal.workspaceId());
            if (workspace == null) {
                throw BusinessException.notFound("工作空间不存在");
            }

            // 2. 幂等请求键检查：重试建站不重复消耗名额
            if (requestKey != null) {
                Site existing = siteMapper.selectOne(
                        new LambdaQueryWrapper<Site>()
                                .eq(Site::getWorkspaceId, workspace.getId())
                                .eq(Site::getCreateRequestKey, requestKey)
                                .last("LIMIT 1")
                );
                if (existing != null) {
                    int pageCount = Math.toIntExact(sitePageMapper.selectCount(
                            new LambdaQueryWrapper<SitePage>()
                                    .eq(SitePage::getWorkspaceId, workspace.getId())
                                    .eq(SitePage::getSiteId, existing.getId())
                    ));
                    return toSiteSummary(existing, pageCount, false);
                }
            }

            // 3. 校验工作空间最大站点数额度（仅计常规站点，回收站站点不占常规名额，Q25、Q53）
            long currentSiteCount = siteMapper.selectCount(
                    new LambdaQueryWrapper<Site>()
                            .eq(Site::getWorkspaceId, workspace.getId())
                            .eq(Site::getInRecycleBin, 0)
            );
            int maxSites = workspace.getMaxSites() == null ? 1 : workspace.getMaxSites();
            if (currentSiteCount >= maxSites) {
                siteLimitExceeded[0] = currentSiteCount;
                siteLimitExceeded[1] = maxSites;
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        ERROR_CODE_SITE_QUOTA_EXCEEDED,
                        "当前工作空间站点数量已达上限（" + currentSiteCount + "/" + maxSites + "），如需增加站点名额请联系平台管理员"
                );
            }

            // 4. 解析目标建站模板与可选指定版本快照（Issue #44，默认取当前最新版）
            SiteTemplate template = resolveTemplate(templateCode);
            String effectiveThemeJson = template.getThemeConfigJson();
            String effectivePagesJson = template.getPagesSnapshotJson();
            if (request.getTemplateVersion() != null) {
                SiteTemplateVersion ver = siteTemplateVersionMapper.selectOne(
                        new LambdaQueryWrapper<SiteTemplateVersion>()
                                .eq(SiteTemplateVersion::getTemplateId, template.getId())
                                .eq(SiteTemplateVersion::getVersionNo, request.getTemplateVersion())
                                .last("LIMIT 1")
                );
                if (ver == null) {
                    throw BusinessException.badRequest("指定模板版本不存在：v" + request.getTemplateVersion());
                }
                effectiveThemeJson = ver.getThemeConfigJson();
                effectivePagesJson = ver.getPagesSnapshotJson();
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            String slug = generateUniqueSlug();
            String testDomain = slug + "." + cjProperties.getSite().getTestDomainSuffix();

            // 5. 写入站点独立副本（ADR-0005）
            Site site = new Site();
            site.setWorkspaceId(workspace.getId());
            site.setName(siteName);
            site.setSlug(slug);
            site.setTestDomain(testDomain);
            site.setTemplateId(template.getId());
            site.setTemplateCode(template.getCode());
            site.setDefaultLanguage(defaultLanguage);
            site.setTimezone(timezone);
            site.setThemeConfigJson(effectiveThemeJson);
            site.setServiceStatus("ACTIVE");
            site.setManualSuspended(0);
            site.setExpiredSuspended(0);
            site.setExpireTime(now.plusYears(1));
            site.setInRecycleBin(0);
            site.setDeletedAt(null);
            site.setPublishStatus("DRAFT");
            site.setCreateRequestKey(requestKey);
            site.setCreateUserId(principal.userId());
            site.setUpdateUserId(principal.userId());
            site.setCreateTime(now);
            site.setUpdateTime(now);
            site.setIsDeleted(0);
            siteMapper.insert(site);

            // 6. 深拷贝模板页面快照为站点独立草稿页面（未发布，Q6、ADR-0005）
            List<SitePage> copiedPages = copyTemplatePages(template.getCode(), effectivePagesJson, site, principal.userId(), now);
            for (SitePage page : copiedPages) {
                sitePageMapper.insert(page);
            }

            log.info("站点创建成功: workspaceId={}, siteId={}, slug={}, templateCode={}, pages={}",
                    workspace.getId(), site.getId(), slug, template.getCode(), copiedPages.size());
            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_CREATE",
                    site.getId(),
                    "SITE",
                    String.valueOf(site.getId()),
                    Map.of("siteName", site.getName(), "testDomain", site.getTestDomain())
            );
            return toSiteSummary(site, copiedPages.size(), true);
        });
        } catch (BusinessException ex) {
            if (siteLimitExceeded[0] >= 0) {
                try {
                    String key = "QUOTA_SITE_LIMIT:" + principal.workspaceId() + ":" + siteLimitExceeded[1]
                            + ":" + LocalDateTime.now(ZoneOffset.UTC).toLocalDate();
                    String title = "站点名额不足：当前已建 " + siteLimitExceeded[0] + " / " + siteLimitExceeded[1] + " 站";
                    String content = "工作空间已达到最大站点数上限（" + siteLimitExceeded[0] + "/" + siteLimitExceeded[1]
                            + "），无法继续新建站点，请联系平台管理员扩容。已有站点与访客访问不受影响。";
                    notificationService.dispatchBusinessNotification(
                            principal.workspaceId(), null, "QUOTA_SITE_LIMIT_REACHED", key,
                            "WORKSPACE", principal.workspaceId(), title, content,
                            "[CJ CMS] 站点名额不足提醒", content
                    );
                } catch (Exception notifEx) {
                    log.warn("发送站点名额不足通知异常（已吞并）: workspaceId={}", principal.workspaceId(), notifEx);
                }
            }
            throw ex;
        }
    }

    private SiteTemplate resolveTemplate(String templateCode) {
        SiteTemplate template;
        if (templateCode != null) {
            template = siteTemplateMapper.selectOne(
                    new LambdaQueryWrapper<SiteTemplate>()
                            .eq(SiteTemplate::getCode, templateCode)
                            .eq(SiteTemplate::getStatus, "ACTIVE")
                            .last("LIMIT 1")
            );
            if (template == null) {
                throw BusinessException.badRequest("指定的建站模板不存在或未启用：" + templateCode);
            }
            return template;
        }
        template = siteTemplateMapper.selectOne(
                new LambdaQueryWrapper<SiteTemplate>()
                        .eq(SiteTemplate::getStatus, "ACTIVE")
                        .eq(SiteTemplate::getIsDefault, 1)
                        .last("LIMIT 1")
        );
        if (template == null) {
            throw BusinessException.badRequest("平台暂未配置可用的默认建站模板");
        }
        return template;
    }

    private String generateUniqueSlug() {
        for (int i = 0; i < 5; i++) {
            String candidate = "site-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            Long exists = siteMapper.selectCount(new LambdaQueryWrapper<Site>().eq(Site::getSlug, candidate));
            if (exists == null || exists == 0L) {
                return candidate;
            }
        }
        return "site-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private List<SitePage> copyTemplatePages(
            String templateCode,
            String pagesSnapshotJson,
            Site site,
            Long operatorId,
            LocalDateTime now
    ) {
        List<SitePage> result = new ArrayList<>();
        try {
            JsonNode pagesNode = objectMapper.readTree(pagesSnapshotJson);
            if (!pagesNode.isArray()) {
                return result;
            }
            int idx = 1;
            for (JsonNode node : pagesNode) {
                SitePage page = new SitePage();
                page.setWorkspaceId(site.getWorkspaceId());
                page.setSiteId(site.getId());
                page.setPageKey(node.path("pageKey").asText("page-" + idx));
                page.setTitle(node.path("title").asText("Untitled Page"));
                page.setPath(node.path("path").asText("/page-" + idx));
                page.setIsHome(node.path("isHome").asBoolean(false) ? 1 : 0);
                JsonNode blocksNode = node.path("blocks");
                page.setDraftBlocksJson(blocksNode.isMissingNode() ? "[]" : objectMapper.writeValueAsString(blocksNode));
                page.setPublishedBlocksJson(null);
                page.setPublishStatus("DRAFT");
                page.setPublishedVersionNo(0);
                page.setDraftVersion(0);
                page.setLastPublishedTime(null);
                page.setSortOrder(node.path("sortOrder").asInt(idx));
                page.setCreateUserId(operatorId);
                page.setUpdateUserId(operatorId);
                page.setCreateTime(now);
                page.setUpdateTime(now);
                page.setIsDeleted(0);
                result.add(page);
                idx++;
            }
            return result;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析建站模板页面快照失败: templateCode=" + templateCode, ex);
        }
    }

    private SiteTemplateResponse toTemplateResponse(SiteTemplate template) {
        SiteTemplateResponse resp = new SiteTemplateResponse();
        resp.setId(String.valueOf(template.getId()));
        resp.setCode(template.getCode());
        resp.setName(template.getName());
        resp.setIndustry(template.getIndustry());
        resp.setDescription(template.getDescription());
        resp.setDefaultTemplate(template.getIsDefault() != null && template.getIsDefault() == 1);
        resp.setTemplateVersion(template.getTemplateVersion() == null ? 1 : template.getTemplateVersion());
        resp.setStatus(template.getStatus());
        resp.setUpdateTime(template.getUpdateTime());
        return resp;
    }

    private SiteSummaryResponse toSiteSummary(Site site, int pageCount, boolean newlyCreated) {
        SiteSummaryResponse resp = new SiteSummaryResponse();
        resp.setId(String.valueOf(site.getId()));
        resp.setWorkspaceId(String.valueOf(site.getWorkspaceId()));
        resp.setName(site.getName());
        resp.setSlug(site.getSlug());
        resp.setTestDomain(site.getTestDomain());
        resp.setTemplateCode(site.getTemplateCode());
        resp.setDefaultLanguage(site.getDefaultLanguage());
        resp.setTimezone(site.getTimezone());
        resp.setServiceStatus(site.getServiceStatus());
        resp.setManualSuspended(site.getManualSuspended() != null && site.getManualSuspended() == 1);
        resp.setExpiredSuspended(site.getExpiredSuspended() != null && site.getExpiredSuspended() == 1);
        resp.setInRecycleBin(site.getInRecycleBin() != null && site.getInRecycleBin() == 1);
        resp.setExpireTime(site.getExpireTime());
        resp.setDeletedAt(site.getDeletedAt());
        resp.setPublishStatus(site.getPublishStatus());
        resp.setPageCount(pageCount);
        resp.setNewlyCreated(newlyCreated);
        resp.setCreateTime(site.getCreateTime());
        resp.setUpdateTime(site.getUpdateTime());
        return resp;
    }

    private SiteDetailResponse.SitePageSummary toPageSummary(SitePage page) {
        SiteDetailResponse.SitePageSummary summary = new SiteDetailResponse.SitePageSummary();
        summary.setId(String.valueOf(page.getId()));
        summary.setPageKey(page.getPageKey());
        summary.setTitle(page.getTitle());
        summary.setPath(page.getPath());
        summary.setHome(page.getIsHome() != null && page.getIsHome() == 1);
        summary.setPublishStatus(page.getPublishStatus());
        summary.setPublishedVersionNo(page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo());
        summary.setDraftBlockCount(countBlocks(page.getDraftBlocksJson()));
        summary.setSortOrder(page.getSortOrder() == null ? 0 : page.getSortOrder());
        summary.setLastPublishedTime(page.getLastPublishedTime());
        summary.setUpdateTime(page.getUpdateTime());
        return summary;
    }

    private int countBlocks(String blocksJson) {
        if (blocksJson == null || blocksJson.isBlank()) {
            return 0;
        }
        try {
            JsonNode node = objectMapper.readTree(blocksJson);
            return node.isArray() ? node.size() : 0;
        } catch (JsonProcessingException ex) {
            return 0;
        }
    }
}
