package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.InquiryCustomFieldSnapshot;
import com.cj.cms.dto.SubmitInquiryRequest;
import com.cj.cms.dto.SubmitInquiryResponse;
import com.cj.cms.dto.WorkspaceInquiryItemResponse;
import com.cj.cms.dto.WorkspaceInquiryPageResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteContactForm;
import com.cj.cms.entity.SiteCustomDomain;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.mapper.SiteContactFormMapper;
import com.cj.cms.mapper.SiteCustomDomainMapper;
import com.cj.cms.mapper.SiteInquiryMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
    private static final String DEFAULT_PRODUCT_FORM_KEY = "product_inquiry";
    private static final String DEFAULT_PRODUCT_FORM_NAME = "产品询盘表单";

    private final SiteMapper siteMapper;
    private final SiteCustomDomainMapper siteCustomDomainMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteInquiryMapper siteInquiryMapper;
    private final SiteContactFormMapper siteContactFormMapper;
    private final SiteFormService siteFormService;
    private final WorkspaceNotificationService workspaceNotificationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteInquiryService(
            SiteMapper siteMapper,
            SiteCustomDomainMapper siteCustomDomainMapper,
            SiteProductMapper siteProductMapper,
            SiteInquiryMapper siteInquiryMapper,
            SiteContactFormMapper siteContactFormMapper,
            SiteFormService siteFormService,
            WorkspaceNotificationService workspaceNotificationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.siteCustomDomainMapper = siteCustomDomainMapper;
        this.siteProductMapper = siteProductMapper;
        this.siteInquiryMapper = siteInquiryMapper;
        this.siteContactFormMapper = siteContactFormMapper;
        this.siteFormService = siteFormService;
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

        Site resolvedSite = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (resolvedSite == null) {
            SiteCustomDomain custom = siteCustomDomainMapper.selectOne(
                    new LambdaQueryWrapper<SiteCustomDomain>()
                            .eq(SiteCustomDomain::getDomainName, host)
                            .eq(SiteCustomDomain::getOwnershipVerified, 1)
                            .eq(SiteCustomDomain::getDnsStatus, "VERIFIED")
                            .last("LIMIT 1")
            );
            if (custom != null) {
                resolvedSite = siteMapper.selectById(custom.getSiteId());
            }
        }
        final Site site = resolvedSite;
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

        String requestedFormKey = request.getFormKey() == null ? "" : request.getFormKey().trim();
        SiteFormService.ValidatedFormSubmission validatedForm = null;
        if (!requestedFormKey.isEmpty() && !DEFAULT_PRODUCT_FORM_KEY.equals(requestedFormKey)) {
            // 按已发布自定义联系表单强校验并冻结字段快照，任意非法值直接拒绝且不产生询盘（Issue #16）
            validatedForm = siteFormService.validateAndSnapshotSubmission(
                    site.getId(), requestedFormKey, request.getCustomFields()
            );
        }

        final SiteFormService.ValidatedFormSubmission finalValidatedForm = validatedForm;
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

                if (finalValidatedForm != null) {
                    entity.setFormId(finalValidatedForm.formId());
                    entity.setFormKey(finalValidatedForm.formKey());
                    entity.setFormNameSnapshot(finalValidatedForm.formName());
                    entity.setFormVersionSnapshot(finalValidatedForm.formVersionNo());
                    entity.setCustomFieldsSnapshotJson(writeCustomFieldsJson(finalValidatedForm.snapshots()));
                } else {
                    entity.setFormId(null);
                    entity.setFormKey(DEFAULT_PRODUCT_FORM_KEY);
                    entity.setFormNameSnapshot(DEFAULT_PRODUCT_FORM_NAME);
                    entity.setFormVersionSnapshot(0);
                    entity.setCustomFieldsSnapshotJson("[]");
                }
                entity.setStarred(0);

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
     * 客户工作台分页查询跨站/单站询盘收件箱（兼容旧 5 参数签名）。
     */
    public WorkspaceInquiryPageResponse listWorkspaceInquiries(
            Long siteId,
            String keyword,
            int page,
            int pageSize,
            AuthPrincipal principal
    ) {
        return listWorkspaceInquiries(siteId, null, null, null, keyword, page, pageSize, principal);
    }

    /**
     * 客户工作台跨站询盘箱分页查询，支持按站点、表单、状态、星标和关键词筛选（Issues #6、#17）。
     * {@code total}、{@code unreadCount}、{@code starredCount} 严格覆盖当前完整筛选范围（跨全部页）。
     */
    public WorkspaceInquiryPageResponse listWorkspaceInquiries(
            Long siteId,
            String formKey,
            String status,
            Boolean starred,
            String keyword,
            int page,
            int pageSize,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        verifyOwnedSiteIfPresent(siteId, workspaceId);

        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        String trimmedFormKey = formKey == null ? "" : formKey.trim();
        String trimmedStatus = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);

        Long totalCount = siteInquiryMapper.selectCount(
                buildWorkspaceQuery(workspaceId, siteId, trimmedFormKey, trimmedStatus, starred, trimmedKeyword)
        );
        long total = totalCount == null ? 0L : totalCount;

        // 完整筛选范围内的未读数（不局限于当前页，与单站明细严格一致，Issue #17）
        LambdaQueryWrapper<SiteInquiry> unreadWrapper = buildWorkspaceQuery(
                workspaceId, siteId, trimmedFormKey, INQUIRY_STATUS_NEW, starred, trimmedKeyword
        );
        Long unreadRaw = (!trimmedStatus.isEmpty() && !INQUIRY_STATUS_NEW.equals(trimmedStatus))
                ? 0L
                : siteInquiryMapper.selectCount(unreadWrapper);
        long unreadCount = unreadRaw == null ? 0L : unreadRaw;

        // 完整筛选范围内的星标数
        LambdaQueryWrapper<SiteInquiry> starredWrapper = buildWorkspaceQuery(
                workspaceId, siteId, trimmedFormKey, trimmedStatus, Boolean.TRUE, trimmedKeyword
        );
        Long starredRaw = Boolean.FALSE.equals(starred)
                ? 0L
                : siteInquiryMapper.selectCount(starredWrapper);
        long starredCount = starredRaw == null ? 0L : starredRaw;

        int offset = (safePage - 1) * safeSize;
        LambdaQueryWrapper<SiteInquiry> listWrapper = buildWorkspaceQuery(
                workspaceId, siteId, trimmedFormKey, trimmedStatus, starred, trimmedKeyword
        )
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
        resp.setUnreadCount(unreadCount);
        resp.setStarredCount(starredCount);
        resp.setAvailableForms(listAvailableFormOptions(workspaceId, siteId));
        resp.setItems(items);
        return resp;
    }

    /**
     * 查询当前授权与筛选范围内的全部匹配询盘（不分页，供受权限约束的 Excel 导出使用，Issue #18）。
     */
    public List<WorkspaceInquiryItemResponse> listAllMatchingInquiriesForExport(
            Long siteId,
            String formKey,
            String status,
            Boolean starred,
            String keyword,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        verifyOwnedSiteIfPresent(siteId, workspaceId);

        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        String trimmedFormKey = formKey == null ? "" : formKey.trim();
        String trimmedStatus = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);

        return siteInquiryMapper.selectList(
                        buildWorkspaceQuery(workspaceId, siteId, trimmedFormKey, trimmedStatus, starred, trimmedKeyword)
                                .orderByDesc(SiteInquiry::getCreateTime)
                                .orderByDesc(SiteInquiry::getId)
                ).stream()
                .map(this::toWorkspaceItem)
                .toList();
    }

    /**
     * 切换询盘星标状态（Issue #17）。
     */
    public WorkspaceInquiryItemResponse toggleStar(Long inquiryId, boolean starred, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        requirePrivacyAccess(principal);
        SiteInquiry inquiry = findOwnedInquiry(inquiryId, workspaceId);
        int targetVal = starred ? 1 : 0;
        if (inquiry.getStarred() == null || inquiry.getStarred() != targetVal) {
            inquiry.setStarred(targetVal);
            inquiry.setUpdateUserId(principal.userId());
            inquiry.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            siteInquiryMapper.updateById(inquiry);
            auditLogService.recordIfImpersonating(
                    principal,
                    starred ? "INQUIRY_STAR" : "INQUIRY_UNSTAR",
                    inquiry.getSiteId(),
                    "SITE_INQUIRY",
                    String.valueOf(inquiry.getId()),
                    Map.of("starred", starred)
            );
        }
        return toWorkspaceItem(inquiry);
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

    private void verifyOwnedSiteIfPresent(Long siteId, Long workspaceId) {
        if (siteId == null) return;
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

    private List<WorkspaceInquiryPageResponse.FormFilterOption> listAvailableFormOptions(Long workspaceId, Long siteId) {
        Map<String, String> options = new LinkedHashMap<>();
        options.put(DEFAULT_PRODUCT_FORM_KEY, DEFAULT_PRODUCT_FORM_NAME);

        LambdaQueryWrapper<SiteContactForm> formWrapper = new LambdaQueryWrapper<SiteContactForm>()
                .eq(SiteContactForm::getWorkspaceId, workspaceId);
        if (siteId != null) {
            formWrapper.eq(SiteContactForm::getSiteId, siteId);
        }
        for (SiteContactForm f : siteContactFormMapper.selectList(formWrapper)) {
            options.putIfAbsent(f.getFormKey(), f.getName());
        }

        LambdaQueryWrapper<SiteInquiry> inqWrapper = new LambdaQueryWrapper<SiteInquiry>()
                .select(SiteInquiry::getFormKey, SiteInquiry::getFormNameSnapshot)
                .eq(SiteInquiry::getWorkspaceId, workspaceId);
        if (siteId != null) {
            inqWrapper.eq(SiteInquiry::getSiteId, siteId);
        }
        for (SiteInquiry inq : siteInquiryMapper.selectList(inqWrapper)) {
            if (inq.getFormKey() != null && !inq.getFormKey().isBlank()) {
                options.putIfAbsent(
                        inq.getFormKey(),
                        (inq.getFormNameSnapshot() != null && !inq.getFormNameSnapshot().isBlank())
                                ? inq.getFormNameSnapshot()
                                : inq.getFormKey()
                );
            }
        }
        List<WorkspaceInquiryPageResponse.FormFilterOption> list = new ArrayList<>();
        options.forEach((k, v) -> list.add(new WorkspaceInquiryPageResponse.FormFilterOption(k, v)));
        return list;
    }

    private LambdaQueryWrapper<SiteInquiry> buildWorkspaceQuery(
            Long workspaceId,
            Long siteId,
            String formKey,
            String status,
            Boolean starred,
            String keyword
    ) {
        LambdaQueryWrapper<SiteInquiry> wrapper = new LambdaQueryWrapper<SiteInquiry>()
                .eq(SiteInquiry::getWorkspaceId, workspaceId);
        if (siteId != null) {
            wrapper.eq(SiteInquiry::getSiteId, siteId);
        }
        if (formKey != null && !formKey.isEmpty()) {
            wrapper.eq(SiteInquiry::getFormKey, formKey);
        }
        if (status != null && !status.isEmpty()) {
            wrapper.eq(SiteInquiry::getStatus, status);
        }
        if (starred != null) {
            wrapper.eq(SiteInquiry::getStarred, starred ? 1 : 0);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(q -> q
                    .like(SiteInquiry::getBuyerName, keyword)
                    .or().like(SiteInquiry::getBuyerEmail, keyword)
                    .or().like(SiteInquiry::getProductNameSnapshot, keyword)
                    .or().like(SiteInquiry::getProductModelSnapshot, keyword)
                    .or().like(SiteInquiry::getFormNameSnapshot, keyword)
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
        dto.setStarred(item.getStarred() != null && item.getStarred() == 1);
        dto.setFormId(item.getFormId() == null ? null : String.valueOf(item.getFormId()));
        dto.setFormKey(item.getFormKey() == null || item.getFormKey().isBlank()
                ? DEFAULT_PRODUCT_FORM_KEY : item.getFormKey());
        dto.setFormName(item.getFormNameSnapshot() == null || item.getFormNameSnapshot().isBlank()
                ? DEFAULT_PRODUCT_FORM_NAME : item.getFormNameSnapshot());
        dto.setFormVersionNo(item.getFormVersionSnapshot() == null ? 0 : item.getFormVersionSnapshot());
        dto.setCustomFields(readCustomFieldsJson(item.getCustomFieldsSnapshotJson()));
        dto.setCreateTime(item.getCreateTime());
        return dto;
    }

    private String writeCustomFieldsJson(List<InquiryCustomFieldSnapshot> snapshots) {
        try {
            return objectMapper.writeValueAsString(snapshots == null ? List.of() : snapshots);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化自定义表单字段快照失败", ex);
        }
    }

    private List<InquiryCustomFieldSnapshot> readCustomFieldsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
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
