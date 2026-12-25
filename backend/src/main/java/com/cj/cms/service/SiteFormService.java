package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.FormFieldDefinition;
import com.cj.cms.dto.InquiryCustomFieldSnapshot;
import com.cj.cms.dto.PublicContactFormResponse;
import com.cj.cms.dto.SaveSiteFormRequest;
import com.cj.cms.dto.SiteContactFormResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteContactForm;
import com.cj.cms.mapper.SiteContactFormMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 站点自定义联系表单配置、发布与提交字段校验服务（Issue #16）。
 * 草稿编辑绝不影响线上已发布表单；访客提交按已发布字段定义强校验并固化快照，确保后续修改表单后历史询盘仍可读。
 */
@Service
public class SiteFormService {

    public static final String DEFAULT_CONTACT_FORM_KEY = "contact";
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("^-?\\d+(\\.\\d+)?$");

    private final SiteMapper siteMapper;
    private final SiteContactFormMapper formMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteFormService(
            SiteMapper siteMapper,
            SiteContactFormMapper formMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.formMapper = formMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询站点下全部自定义联系表单（若尚无默认 contact 表单则自动初始化一条草稿）。
     */
    public List<SiteContactFormResponse> listSiteForms(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        ensureDefaultContactForm(site, principal.userId());
        List<SiteContactForm> forms = formMapper.selectList(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getWorkspaceId, workspaceId)
                        .eq(SiteContactForm::getSiteId, site.getId())
                        .orderByAsc(SiteContactForm::getCreateTime)
                        .orderByAsc(SiteContactForm::getId)
        );
        return forms.stream().map(this::toWorkspaceResponse).toList();
    }

    /**
     * 新增自定义联系表单（草稿态）。
     */
    public SiteContactFormResponse createForm(Long siteId, SaveSiteFormRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        List<FormFieldDefinition> normalizedFields = normalizeAndValidateFieldDefs(request.getFields());
        String name = request.getName().trim();

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            String formKey = resolveNewFormKey(site.getId(), request.getFormKey(), name);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            SiteContactForm form = new SiteContactForm();
            form.setWorkspaceId(workspaceId);
            form.setSiteId(site.getId());
            form.setFormKey(formKey);
            form.setName(name);
            form.setDraftFieldsJson(writeFieldsJson(normalizedFields));
            form.setPublishedFieldsJson(null);
            form.setPublishStatus(STATUS_DRAFT);
            form.setPublishedVersionNo(0);
            form.setLastPublishedTime(null);
            form.setCreateUserId(principal.userId());
            form.setUpdateUserId(principal.userId());
            form.setCreateTime(now);
            form.setUpdateTime(now);
            form.setIsDeleted(0);
            formMapper.insert(form);

            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_FORM_CREATE",
                    site.getId(),
                    "SITE_CONTACT_FORM",
                    String.valueOf(form.getId()),
                    Map.of("formKey", formKey, "name", name)
            );
            return toWorkspaceResponse(form);
        });
    }

    /**
     * 更新自定义表单草稿（不影响线上已发布表单定义）。
     */
    public SiteContactFormResponse updateFormDraft(
            Long siteId,
            Long formId,
            SaveSiteFormRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        List<FormFieldDefinition> normalizedFields = normalizeAndValidateFieldDefs(request.getFields());
        String name = request.getName().trim();

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteContactForm form = findOwnedForm(formId, site.getId(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            form.setName(name);
            form.setDraftFieldsJson(writeFieldsJson(normalizedFields));
            form.setUpdateUserId(principal.userId());
            form.setUpdateTime(now);
            formMapper.updateById(form);

            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_FORM_UPDATE",
                    site.getId(),
                    "SITE_CONTACT_FORM",
                    String.valueOf(form.getId()),
                    Map.of("formKey", form.getFormKey(), "fieldCount", normalizedFields.size())
            );
            return toWorkspaceResponse(form);
        });
    }

    /**
     * 发布自定义表单，生成新的已发布快照并递增版本号。
     */
    public SiteContactFormResponse publishForm(Long siteId, Long formId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteContactForm form = findOwnedForm(formId, site.getId(), workspaceId);
            List<FormFieldDefinition> draftFields = readFieldsJson(form.getDraftFieldsJson());
            normalizeAndValidateFieldDefs(draftFields);

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVersion = (form.getPublishedVersionNo() == null ? 0 : form.getPublishedVersionNo()) + 1;

            form.setPublishedFieldsJson(form.getDraftFieldsJson());
            form.setPublishStatus(STATUS_PUBLISHED);
            form.setPublishedVersionNo(nextVersion);
            form.setLastPublishedTime(now);
            form.setUpdateUserId(principal.userId());
            form.setUpdateTime(now);
            formMapper.updateById(form);

            auditLogService.recordIfImpersonating(
                    principal,
                    "SITE_FORM_PUBLISH",
                    site.getId(),
                    "SITE_CONTACT_FORM",
                    String.valueOf(form.getId()),
                    Map.of("formKey", form.getFormKey(), "versionNo", nextVersion)
            );
            return toWorkspaceResponse(form);
        });
    }

    /**
     * 公开端按域名与表单标识查询已发布联系表单（未发布或停服返回 404）。
     */
    public PublicContactFormResponse resolvePublicForm(String rawHost, String formKey) {
        String host = normalizeHost(rawHost);
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            throw BusinessException.notFound("站点不存在或已暂停服务");
        }
        String effectiveKey = (formKey == null || formKey.isBlank()) ? DEFAULT_CONTACT_FORM_KEY : formKey.trim();
        PublicContactFormResponse resp = findPublishedPublicForm(site.getId(), effectiveKey);
        if (resp == null) {
            throw BusinessException.notFound("联系表单尚未发布");
        }
        return resp;
    }

    /**
     * 查询指定站点已发布的表单公开快照（未发布时返回 null，用于公开页面挂载）。
     */
    public PublicContactFormResponse findPublishedPublicForm(Long siteId, String formKey) {
        SiteContactForm form = formMapper.selectOne(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getSiteId, siteId)
                        .eq(SiteContactForm::getFormKey, formKey)
                        .eq(SiteContactForm::getPublishStatus, STATUS_PUBLISHED)
                        .isNotNull(SiteContactForm::getPublishedFieldsJson)
                        .last("LIMIT 1")
        );
        if (form == null) {
            return null;
        }
        PublicContactFormResponse resp = new PublicContactFormResponse();
        resp.setFormId(String.valueOf(form.getId()));
        resp.setFormKey(form.getFormKey());
        resp.setName(form.getName());
        resp.setPublishedVersionNo(form.getPublishedVersionNo() == null ? 1 : form.getPublishedVersionNo());
        resp.setFields(readFieldsJson(form.getPublishedFieldsJson()));
        return resp;
    }

    /**
     * 校验买家针对已发布自定义表单提交的字段值，并返回冻结后的字段快照列表（Issue #16）。
     * 任意必填缺失或类型/枚举值非法均抛出 400 异常，确保不会产生脏询盘。
     */
    public ValidatedFormSubmission validateAndSnapshotSubmission(
            Long siteId,
            String formKey,
            Map<String, String> submittedValues
    ) {
        SiteContactForm form = formMapper.selectOne(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getSiteId, siteId)
                        .eq(SiteContactForm::getFormKey, formKey)
                        .eq(SiteContactForm::getPublishStatus, STATUS_PUBLISHED)
                        .isNotNull(SiteContactForm::getPublishedFieldsJson)
                        .last("LIMIT 1")
        );
        if (form == null) {
            throw BusinessException.badRequest("目标联系表单不存在或尚未发布");
        }

        List<FormFieldDefinition> publishedFields = readFieldsJson(form.getPublishedFieldsJson());
        List<InquiryCustomFieldSnapshot> snapshots = new ArrayList<>();

        for (FormFieldDefinition def : publishedFields) {
            String rawVal = submittedValues == null ? null : submittedValues.get(def.getKey());
            String value = rawVal == null ? "" : rawVal.trim();

            if (def.isRequired() && value.isEmpty()) {
                throw BusinessException.badRequest("Please fill in required field: " + def.getLabel());
            }
            if (!value.isEmpty()) {
                if (value.length() > 2000) {
                    throw BusinessException.badRequest("Field value is too long: " + def.getLabel());
                }
                switch (def.getType()) {
                    case "EMAIL" -> {
                        if (!EMAIL_PATTERN.matcher(value).matches()) {
                            throw BusinessException.badRequest("Invalid email format for field: " + def.getLabel());
                        }
                    }
                    case "NUMBER" -> {
                        if (!NUMBER_PATTERN.matcher(value).matches()) {
                            throw BusinessException.badRequest("Please enter a valid number for field: " + def.getLabel());
                        }
                    }
                    case "SELECT" -> {
                        List<String> allowed = def.getOptions() == null ? List.of() : def.getOptions();
                        if (!allowed.contains(value)) {
                            throw BusinessException.badRequest("Invalid option selected for field: " + def.getLabel());
                        }
                    }
                    default -> {
                        // TEXT / TEXTAREA / PHONE 已做长度与去空白校验
                    }
                }
            }
            snapshots.add(new InquiryCustomFieldSnapshot(def.getKey(), def.getLabel(), def.getType(), value));
        }

        return new ValidatedFormSubmission(
                form.getId(),
                form.getFormKey(),
                form.getName(),
                form.getPublishedVersionNo() == null ? 1 : form.getPublishedVersionNo(),
                snapshots
        );
    }

    private void ensureDefaultContactForm(Site site, Long operatorId) {
        Long count = formMapper.selectCount(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getSiteId, site.getId())
                        .eq(SiteContactForm::getFormKey, DEFAULT_CONTACT_FORM_KEY)
        );
        if (count != null && count > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<FormFieldDefinition> defaultFields = List.of(
                new FormFieldDefinition("country", "Country / Region", "TEXT", false, "e.g. Germany", List.of()),
                new FormFieldDefinition("order_volume", "Estimated Order Volume", "SELECT", false, "",
                        List.of("Sample Order", "100 - 500 pcs", "500+ pcs"))
        );
        SiteContactForm form = new SiteContactForm();
        form.setWorkspaceId(site.getWorkspaceId());
        form.setSiteId(site.getId());
        form.setFormKey(DEFAULT_CONTACT_FORM_KEY);
        form.setName("Contact Us");
        form.setDraftFieldsJson(writeFieldsJson(defaultFields));
        form.setPublishedFieldsJson(null);
        form.setPublishStatus(STATUS_DRAFT);
        form.setPublishedVersionNo(0);
        form.setCreateUserId(operatorId);
        form.setUpdateUserId(operatorId);
        form.setCreateTime(now);
        form.setUpdateTime(now);
        form.setIsDeleted(0);
        formMapper.insert(form);
    }

    private List<FormFieldDefinition> normalizeAndValidateFieldDefs(List<FormFieldDefinition> rawFields) {
        if (rawFields == null || rawFields.isEmpty()) {
            return List.of();
        }
        Set<String> seenKeys = new LinkedHashSet<>();
        List<FormFieldDefinition> normalized = new ArrayList<>();
        for (FormFieldDefinition def : rawFields) {
            if (def == null) continue;
            String key = def.getKey() == null ? "" : def.getKey().trim();
            String label = def.getLabel() == null ? "" : def.getLabel().trim();
            String type = def.getType() == null ? "TEXT" : def.getType().trim().toUpperCase(Locale.ROOT);
            if (key.isEmpty() || label.isEmpty()) {
                throw BusinessException.badRequest("自定义字段的键与标签不能为空");
            }
            if (!seenKeys.add(key.toLowerCase(Locale.ROOT))) {
                throw BusinessException.badRequest("存在重复的表单字段键：" + key);
            }
            List<String> cleanOptions = new ArrayList<>();
            if ("SELECT".equals(type)) {
                if (def.getOptions() != null) {
                    for (String opt : def.getOptions()) {
                        if (opt != null && !opt.trim().isEmpty()) {
                            cleanOptions.add(opt.trim());
                        }
                    }
                }
                if (cleanOptions.isEmpty()) {
                    throw BusinessException.badRequest("下拉选择字段「" + label + "」至少需要配置 1 个选项");
                }
            }
            normalized.add(new FormFieldDefinition(
                    key,
                    label,
                    type,
                    def.isRequired(),
                    def.getPlaceholder() == null ? "" : def.getPlaceholder().trim(),
                    cleanOptions
            ));
        }
        return normalized;
    }

    private String resolveNewFormKey(Long siteId, String rawKey, String name) {
        String candidate = (rawKey != null && !rawKey.isBlank())
                ? rawKey.trim().toLowerCase(Locale.ROOT)
                : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("(^_+|_+$)", "");
        if (candidate.isEmpty()) {
            candidate = "form_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        }
        if (candidate.length() > 48) {
            candidate = candidate.substring(0, 48);
        }
        Long exists = formMapper.selectCount(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getSiteId, siteId)
                        .eq(SiteContactForm::getFormKey, candidate)
        );
        if (exists != null && exists > 0) {
            throw BusinessException.conflict("表单标识「" + candidate + "」已存在，请更换标识");
        }
        return candidate;
    }

    private SiteContactFormResponse toWorkspaceResponse(SiteContactForm form) {
        SiteContactFormResponse resp = new SiteContactFormResponse();
        resp.setId(String.valueOf(form.getId()));
        resp.setSiteId(String.valueOf(form.getSiteId()));
        resp.setFormKey(form.getFormKey());
        resp.setName(form.getName());
        resp.setDraftFields(readFieldsJson(form.getDraftFieldsJson()));
        resp.setPublishedFields(readFieldsJson(form.getPublishedFieldsJson()));
        resp.setPublishStatus(form.getPublishStatus());
        resp.setPublishedVersionNo(form.getPublishedVersionNo() == null ? 0 : form.getPublishedVersionNo());
        resp.setLastPublishedTime(form.getLastPublishedTime());
        resp.setUpdateTime(form.getUpdateTime());
        return resp;
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private SiteContactForm findOwnedForm(Long formId, Long siteId, Long workspaceId) {
        SiteContactForm form = formMapper.selectOne(
                new LambdaQueryWrapper<SiteContactForm>()
                        .eq(SiteContactForm::getId, formId)
                        .eq(SiteContactForm::getSiteId, siteId)
                        .eq(SiteContactForm::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (form == null) {
            throw BusinessException.notFound("表单不存在或无权访问");
        }
        return form;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private String normalizeHost(String rawHost) {
        if (rawHost == null) return "";
        String trimmed = rawHost.trim().toLowerCase(Locale.ROOT);
        int commaIdx = trimmed.indexOf(',');
        if (commaIdx >= 0) trimmed = trimmed.substring(0, commaIdx).trim();
        int colonIdx = trimmed.indexOf(':');
        if (colonIdx >= 0) trimmed = trimmed.substring(0, colonIdx).trim();
        return trimmed;
    }

    private String writeFieldsJson(List<FormFieldDefinition> fields) {
        try {
            return objectMapper.writeValueAsString(fields);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化表单字段失败", ex);
        }
    }

    private List<FormFieldDefinition> readFieldsJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    public record ValidatedFormSubmission(
            Long formId,
            String formKey,
            String formName,
            int formVersionNo,
            List<InquiryCustomFieldSnapshot> snapshots
    ) {
    }
}
