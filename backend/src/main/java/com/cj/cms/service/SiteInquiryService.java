package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.SubmitInquiryRequest;
import com.cj.cms.dto.SubmitInquiryResponse;
import com.cj.cms.dto.WorkspaceInquiryItemResponse;
import com.cj.cms.dto.WorkspaceInquiryPageResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.mapper.SiteInquiryMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 访客公开询盘提交与客户工作台收件查询服务（Issue #6 · Q17、Q23、Q48、Q57）。
 * 1. 公开提交按访问域名定位活跃站点，按已发布产品固化原产品快照，并通过 {@code (site_id, submission_key)} 实现超时重试幂等防重；
 * 2. 后台收件严格按 {@code workspace_id} 与 {@code site_id} 归属校验，跨工作空间不可见。
 */
@Service
public class SiteInquiryService {

    private static final Logger log = LoggerFactory.getLogger(SiteInquiryService.class);
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String INQUIRY_STATUS_NEW = "NEW";
    private static final String INQUIRY_STATUS_READ = "READ";

    private final SiteMapper siteMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteInquiryMapper siteInquiryMapper;
    private final WorkspaceNotificationService workspaceNotificationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteInquiryService(
            SiteMapper siteMapper,
            SiteProductMapper siteProductMapper,
            SiteInquiryMapper siteInquiryMapper,
            WorkspaceNotificationService workspaceNotificationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteProductMapper = siteProductMapper;
        this.siteInquiryMapper = siteInquiryMapper;
        this.workspaceNotificationService = workspaceNotificationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 接收访客在公开站点提交的询盘。
     * 相同 {@code submissionKey} 的超时重试幂等返回已有询盘（不重复入库）；
     * 写入失败抛出异常回滚，绝不返回成功。
     */
    public SubmitInquiryResponse submitPublicInquiry(
            String rawHost,
            SubmitInquiryRequest request,
            String clientIp,
            String userAgent
    ) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            throw BusinessException.notFound("未指定有效的访问域名");
        }
        String submissionKey = request.getSubmissionKey().trim();

        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }

        // 先查幂等键，已存在则直接返回，避免无谓的写锁竞争
        SiteInquiry existing = findBySubmissionKey(site.getId(), submissionKey);
        if (existing != null) {
            log.info("询盘幂等重试命中已有记录: workspaceId={}, siteId={}, inquiryId={}, submissionKey={}",
                    site.getWorkspaceId(), site.getId(), existing.getId(), submissionKey);
            return toSubmitResponse(existing, false);
        }

        ProductSnapshot productSnapshot = resolvePublishedProductSnapshot(site.getId(), request.getProductSlug());

        try {
            boolean[] insertedFlag = { false };
            SiteInquiry created = transactionTemplate.execute(status -> {
                SiteInquiry recheck = findBySubmissionKey(site.getId(), submissionKey);
                if (recheck != null) {
                    return recheck;
                }

                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                SiteInquiry entity = new SiteInquiry();
                entity.setWorkspaceId(site.getWorkspaceId());
                entity.setSiteId(site.getId());
                entity.setSiteNameSnapshot(site.getName());
                entity.setSiteHost(host);
                entity.setSubmissionKey(submissionKey);

                if (productSnapshot != null) {
                    entity.setProductId(productSnapshot.productId());
                    entity.setProductSlug(productSnapshot.slug());
                    entity.setProductNameSnapshot(productSnapshot.name());
                    entity.setProductModelSnapshot(productSnapshot.modelNo());
                    entity.setProductVersionSnapshot(productSnapshot.versionNo());
                } else {
                    entity.setProductId(null);
                    entity.setProductSlug("");
                    entity.setProductNameSnapshot("");
                    entity.setProductModelSnapshot("");
                    entity.setProductVersionSnapshot(0);
                }

                entity.setBuyerName(request.getBuyerName().trim());
                entity.setBuyerEmail(request.getBuyerEmail().trim());
                entity.setBuyerPhone(safeTrim(request.getBuyerPhone(), 64));
                entity.setBuyerCompany(safeTrim(request.getBuyerCompany(), 160));
                entity.setQuantity(safeTrim(request.getQuantity(), 64));
                entity.setMessage(request.getMessage().trim());
                entity.setSourcePageUrl(safeTrim(request.getSourcePageUrl(), 512));
                entity.setSourcePath(resolveSourcePath(request.getSourcePath(), productSnapshot));
                entity.setUtmSource(safeTrim(request.getUtmSource(), 128));
                entity.setUtmMedium(safeTrim(request.getUtmMedium(), 128));
                entity.setUtmCampaign(safeTrim(request.getUtmCampaign(), 128));
                entity.setReferrerUrl(safeTrim(request.getReferrerUrl(), 512));
                entity.setVisitorKey(safeTrim(request.getVisitorKey(), 64));
                entity.setClientIp(safeTrim(clientIp, 64));
                entity.setUserAgent(safeTrim(userAgent, 512));
                entity.setStatus(INQUIRY_STATUS_NEW);
                entity.setCreateUserId(0L);
                entity.setUpdateUserId(0L);
                entity.setCreateTime(now);
                entity.setUpdateTime(now);
                entity.setIsDeleted(0);
                siteInquiryMapper.insert(entity);
                insertedFlag[0] = true;
                return entity;
            });

            log.info("买家询盘入库成功: workspaceId={}, siteId={}, inquiryId={}, productSlug={}, submissionKey={}, newlyCreated={}",
                    site.getWorkspaceId(), site.getId(), created.getId(), created.getProductSlug(), submissionKey, insertedFlag[0]);

            // 仅新入库询盘触发双渠道通知；任何通知/邮件异常绝不回滚询盘或向买家报错（Issue #7 · Q57）
            if (insertedFlag[0]) {
                try {
                    workspaceNotificationService.dispatchInquiryNotification(created);
                } catch (Exception ex) {
                    log.error("询盘双渠道通知派发异常（已吞并避免影响买家提交）: inquiryId={}", created.getId(), ex);
                }
            }
            return toSubmitResponse(created, insertedFlag[0]);
        } catch (DuplicateKeyException dupEx) {
            SiteInquiry concurrentExisting = findBySubmissionKey(site.getId(), submissionKey);
            if (concurrentExisting != null) {
                log.info("并发重复提交命中唯一键幂等返回: siteId={}, inquiryId={}, submissionKey={}",
                        site.getId(), concurrentExisting.getId(), submissionKey);
                return toSubmitResponse(concurrentExisting, false);
            }
            throw dupEx;
        }
    }

    /**
     * 客户工作台分页查询询盘收件箱，支持按站点和关键词筛选，总数严格覆盖当前工作空间完整范围（Q48）。
     */
    public WorkspaceInquiryPageResponse listWorkspaceInquiries(
            Long siteId,
            String keyword,
            int page,
            int pageSize,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));

        if (siteId != null) {
            Site owned = siteMapper.selectOne(
                    new LambdaQueryWrapper<Site>()
                            .eq(Site::getId, siteId)
                            .eq(Site::getWorkspaceId, workspaceId)
                            .last("LIMIT 1")
            );
            if (owned == null) {
                throw BusinessException.notFound("站点不存在或无权访问");
            }
        }

        String trimmedKeyword = keyword == null ? "" : keyword.trim();

        LambdaQueryWrapper<SiteInquiry> countWrapper = buildWorkspaceQuery(workspaceId, siteId, trimmedKeyword);
        Long totalCount = siteInquiryMapper.selectCount(countWrapper);
        long total = totalCount == null ? 0L : totalCount;

        int offset = (safePage - 1) * safeSize;
        LambdaQueryWrapper<SiteInquiry> listWrapper = buildWorkspaceQuery(workspaceId, siteId, trimmedKeyword)
                .orderByDesc(SiteInquiry::getCreateTime)
                .orderByDesc(SiteInquiry::getId)
                .last("LIMIT " + safeSize + " OFFSET " + offset);

        List<WorkspaceInquiryItemResponse> items = siteInquiryMapper.selectList(listWrapper).stream()
                .map(this::toWorkspaceItem)
                .toList();

        WorkspaceInquiryPageResponse resp = new WorkspaceInquiryPageResponse();
        resp.setPage(safePage);
        resp.setPageSize(safeSize);
        resp.setTotal(total);
        resp.setItems(items);
        return resp;
    }

    /**
     * 客户工作台查询单条询盘详情，严格校验工作空间归属（跨工作空间返回 404）。
     */
    public WorkspaceInquiryItemResponse getWorkspaceInquiryDetail(Long inquiryId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        SiteInquiry inquiry = findOwnedInquiry(inquiryId, workspaceId);
        return toWorkspaceItem(inquiry);
    }

    /**
     * 标记询盘为已读，保留审计字段。
     */
    public WorkspaceInquiryItemResponse markAsRead(Long inquiryId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        SiteInquiry inquiry = findOwnedInquiry(inquiryId, workspaceId);
        if (INQUIRY_STATUS_NEW.equals(inquiry.getStatus())) {
            inquiry.setStatus(INQUIRY_STATUS_READ);
            inquiry.setUpdateUserId(principal.userId());
            inquiry.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            siteInquiryMapper.updateById(inquiry);
            auditLogService.recordIfImpersonating(
                    principal,
                    "INQUIRY_MARK_READ",
                    inquiry.getSiteId(),
                    "SITE_INQUIRY",
                    String.valueOf(inquiry.getId()),
                    Map.of("buyerEmail", inquiry.getBuyerEmail())
            );
        }
        return toWorkspaceItem(inquiry);
    }

    private void requirePrivacyAccess(AuthPrincipal principal) {
        if (!principal.canAccessPrivacyData()) {
            throw BusinessException.forbidden("当前代运营会话未获得询盘等隐私数据访问授权");
        }
    }

    private LambdaQueryWrapper<SiteInquiry> buildWorkspaceQuery(Long workspaceId, Long siteId, String keyword) {
        LambdaQueryWrapper<SiteInquiry> wrapper = new LambdaQueryWrapper<SiteInquiry>()
                .eq(SiteInquiry::getWorkspaceId, workspaceId);
        if (siteId != null) {
            wrapper.eq(SiteInquiry::getSiteId, siteId);
        }
        if (!keyword.isEmpty()) {
            wrapper.and(q -> q
                    .like(SiteInquiry::getBuyerName, keyword)
                    .or().like(SiteInquiry::getBuyerEmail, keyword)
                    .or().like(SiteInquiry::getProductNameSnapshot, keyword)
                    .or().like(SiteInquiry::getProductModelSnapshot, keyword)
                    .or().like(SiteInquiry::getMessage, keyword)
            );
        }
        return wrapper;
    }

    private SiteInquiry findBySubmissionKey(Long siteId, String submissionKey) {
        return siteInquiryMapper.selectOne(
                new LambdaQueryWrapper<SiteInquiry>()
                        .eq(SiteInquiry::getSiteId, siteId)
                        .eq(SiteInquiry::getSubmissionKey, submissionKey)
                        .last("LIMIT 1")
        );
    }

    private SiteInquiry findOwnedInquiry(Long inquiryId, Long workspaceId) {
        SiteInquiry inquiry = siteInquiryMapper.selectOne(
                new LambdaQueryWrapper<SiteInquiry>()
                        .eq(SiteInquiry::getId, inquiryId)
                        .eq(SiteInquiry::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (inquiry == null) {
            throw BusinessException.notFound("询盘记录不存在或无权访问");
        }
        return inquiry;
    }

    private ProductSnapshot resolvePublishedProductSnapshot(Long siteId, String rawSlug) {
        if (rawSlug == null || rawSlug.isBlank()) {
            return null;
        }
        String slug = rawSlug.trim();
        SiteProduct product = siteProductMapper.selectOne(
                new LambdaQueryWrapper<SiteProduct>()
                        .eq(SiteProduct::getSiteId, siteId)
                        .eq(SiteProduct::getSlug, slug)
                        .eq(SiteProduct::getPublishStatus, STATUS_PUBLISHED)
                        .last("LIMIT 1")
        );
        if (product == null || product.getPublishedSnapshotJson() == null) {
            throw BusinessException.notFound("目标产品不存在或尚未发布");
        }
        try {
            JsonNode snap = objectMapper.readTree(product.getPublishedSnapshotJson());
            String snapSlug = snap.path("slug").asText(product.getSlug());
            String snapName = snap.path("name").asText(product.getName());
            String snapModel = snap.path("modelNo").asText("");
            int versionNo = product.getPublishedVersionNo() == null ? 1 : product.getPublishedVersionNo();
            return new ProductSnapshot(product.getId(), snapSlug, snapName, snapModel, versionNo);
        } catch (Exception ex) {
            throw new IllegalStateException("读取产品已发布快照失败", ex);
        }
    }

    private String resolveSourcePath(String rawPath, ProductSnapshot productSnapshot) {
        String trimmed = safeTrim(rawPath, 255);
        if (!trimmed.isEmpty()) {
            return trimmed;
        }
        if (productSnapshot != null) {
            return "/products/" + productSnapshot.slug();
        }
        return "/";
    }

    private SubmitInquiryResponse toSubmitResponse(SiteInquiry entity, boolean newlyCreated) {
        SubmitInquiryResponse resp = new SubmitInquiryResponse();
        resp.setInquiryId(String.valueOf(entity.getId()));
        resp.setNewlyCreated(newlyCreated);
        resp.setSubmittedTime(entity.getCreateTime());
        return resp;
    }

    private WorkspaceInquiryItemResponse toWorkspaceItem(SiteInquiry item) {
        WorkspaceInquiryItemResponse dto = new WorkspaceInquiryItemResponse();
        dto.setId(String.valueOf(item.getId()));
        dto.setSiteId(String.valueOf(item.getSiteId()));
        dto.setSiteName(item.getSiteNameSnapshot());
        dto.setSiteHost(item.getSiteHost());
        dto.setProductId(item.getProductId() == null ? null : String.valueOf(item.getProductId()));
        dto.setProductSlug(item.getProductSlug());
        dto.setProductName(item.getProductNameSnapshot());
        dto.setProductModelNo(item.getProductModelSnapshot());
        dto.setProductVersionNo(item.getProductVersionSnapshot() == null ? 0 : item.getProductVersionSnapshot());
        dto.setBuyerName(item.getBuyerName());
        dto.setBuyerEmail(item.getBuyerEmail());
        dto.setBuyerPhone(item.getBuyerPhone());
        dto.setBuyerCompany(item.getBuyerCompany());
        dto.setQuantity(item.getQuantity());
        dto.setMessage(item.getMessage());
        dto.setSourcePageUrl(item.getSourcePageUrl());
        dto.setSourcePath(item.getSourcePath());
        dto.setUtmSource(item.getUtmSource());
        dto.setUtmMedium(item.getUtmMedium());
        dto.setUtmCampaign(item.getUtmCampaign());
        dto.setReferrerUrl(item.getReferrerUrl());
        dto.setClientIp(item.getClientIp());
        dto.setUserAgent(item.getUserAgent());
        dto.setStatus(item.getStatus());
        dto.setCreateTime(item.getCreateTime());
        return dto;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private String normalizeHost(String rawHost) {
        if (rawHost == null) {
            return "";
        }
        String trimmed = rawHost.trim().toLowerCase(Locale.ROOT);
        int commaIdx = trimmed.indexOf(',');
        if (commaIdx >= 0) {
            trimmed = trimmed.substring(0, commaIdx).trim();
        }
        int colonIdx = trimmed.indexOf(':');
        if (colonIdx >= 0) {
            trimmed = trimmed.substring(0, colonIdx).trim();
        }
        return trimmed;
    }

    private String safeTrim(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private record ProductSnapshot(
            Long productId,
            String slug,
            String name,
            String modelNo,
            int versionNo
    ) {
    }
}
