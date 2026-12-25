package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.ContentVersionItemResponse;
import com.cj.cms.dto.SaveSiteTemplateRequest;
import com.cj.cms.dto.SiteTemplateResponse;
import com.cj.cms.entity.SiteTemplate;
import com.cj.cms.entity.SiteTemplateVersion;
import com.cj.cms.mapper.SiteTemplateMapper;
import com.cj.cms.mapper.SiteTemplateVersionMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 平台管理员建站模板管理与版本化上架服务（Issue #44 · Q5、Q22、Q33）。
 * 每次更新模板均递增版本并写入不可变快照，绝不修改任何已建老站。
 */
@Service
public class PlatformTemplateService {

    private static final Logger log = LoggerFactory.getLogger(PlatformTemplateService.class);

    private final SiteTemplateMapper templateMapper;
    private final SiteTemplateVersionMapper versionMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public PlatformTemplateService(
            SiteTemplateMapper templateMapper,
            SiteTemplateVersionMapper versionMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.templateMapper = templateMapper;
        this.versionMapper = versionMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    public List<SiteTemplateResponse> listAllTemplates() {
        return templateMapper.selectList(
                new LambdaQueryWrapper<SiteTemplate>()
                        .orderByDesc(SiteTemplate::getIsDefault)
                        .orderByAsc(SiteTemplate::getId)
        ).stream().map(this::toAdminResponse).toList();
    }

    public SiteTemplateResponse createTemplate(SaveSiteTemplateRequest request, AuthPrincipal admin) {
        String code = request.getCode() == null ? "" : request.getCode().trim().toLowerCase(Locale.ROOT);
        if (code.isEmpty() || !code.matches("^[a-z0-9\\-]+$")) {
            throw BusinessException.badRequest("模板编码仅允许小写字母、数字和短横线");
        }
        validateJsonObject(request.getThemeConfigJson(), "主题配置");
        validateJsonArray(request.getPagesSnapshotJson(), "页面快照");
        String statusVal = "DISABLED".equalsIgnoreCase(request.getStatus()) ? "DISABLED" : "ACTIVE";

        return transactionTemplate.execute(st -> {
            Long exists = templateMapper.selectCount(new LambdaQueryWrapper<SiteTemplate>().eq(SiteTemplate::getCode, code));
            if (exists != null && exists > 0L) {
                throw BusinessException.conflict("模板编码已存在：" + code);
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SiteTemplate tpl = new SiteTemplate();
            tpl.setCode(code);
            tpl.setName(request.getName().trim());
            tpl.setIndustry(request.getIndustry().trim());
            tpl.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
            tpl.setIsDefault(0);
            tpl.setTemplateVersion(1);
            tpl.setThemeConfigJson(request.getThemeConfigJson().trim());
            tpl.setPagesSnapshotJson(request.getPagesSnapshotJson().trim());
            tpl.setStatus(statusVal);
            tpl.setCreateUserId(admin.userId());
            tpl.setUpdateUserId(admin.userId());
            tpl.setCreateTime(now);
            tpl.setUpdateTime(now);
            tpl.setIsDeleted(0);
            templateMapper.insert(tpl);

            insertVersionSnapshot(tpl, admin.userId(), now);

            log.info("平台新增建站模板成功: code={}, version=1, operator={}", code, admin.username());
            auditLogService.record(
                    admin, "TEMPLATE_CREATE", null, null, "SITE_TEMPLATE",
                    String.valueOf(tpl.getId()), "上架新模板", Map.of("code", code, "version", 1)
            );
            return toAdminResponse(tpl);
        });
    }

    /**
     * 更新建站模板并生成新版本快照（绝不触碰任何已创建客户站点，Issue #44）。
     */
    public SiteTemplateResponse updateTemplate(Long templateId, SaveSiteTemplateRequest request, AuthPrincipal admin) {
        validateJsonObject(request.getThemeConfigJson(), "主题配置");
        validateJsonArray(request.getPagesSnapshotJson(), "页面快照");

        return transactionTemplate.execute(st -> {
            SiteTemplate tpl = templateMapper.selectById(templateId);
            if (tpl == null) {
                throw BusinessException.notFound("模板不存在");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVersion = (tpl.getTemplateVersion() == null ? 1 : tpl.getTemplateVersion()) + 1;
            tpl.setName(request.getName().trim());
            tpl.setIndustry(request.getIndustry().trim());
            tpl.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
            tpl.setThemeConfigJson(request.getThemeConfigJson().trim());
            tpl.setPagesSnapshotJson(request.getPagesSnapshotJson().trim());
            tpl.setTemplateVersion(nextVersion);
            if (request.getStatus() != null && !request.getStatus().isBlank()) {
                tpl.setStatus("DISABLED".equalsIgnoreCase(request.getStatus()) ? "DISABLED" : "ACTIVE");
            }
            tpl.setUpdateUserId(admin.userId());
            tpl.setUpdateTime(now);
            templateMapper.updateById(tpl);

            insertVersionSnapshot(tpl, admin.userId(), now);

            log.info("平台更新建站模板成功（不影响老站）: code={}, version={}, operator={}",
                    tpl.getCode(), nextVersion, admin.username());
            auditLogService.record(
                    admin, "TEMPLATE_UPDATE", null, null, "SITE_TEMPLATE",
                    String.valueOf(tpl.getId()), "发布模板新版 v" + nextVersion,
                    Map.of("code", tpl.getCode(), "version", nextVersion)
            );
            return toAdminResponse(tpl);
        });
    }

    public SiteTemplateResponse updateTemplateStatus(Long templateId, String rawStatus, AuthPrincipal admin) {
        String normalized = "DISABLED".equalsIgnoreCase(rawStatus) ? "DISABLED" : "ACTIVE";
        return transactionTemplate.execute(st -> {
            SiteTemplate tpl = templateMapper.selectById(templateId);
            if (tpl == null) throw BusinessException.notFound("模板不存在");
            tpl.setStatus(normalized);
            tpl.setUpdateUserId(admin.userId());
            tpl.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            templateMapper.updateById(tpl);
            auditLogService.record(
                    admin, "TEMPLATE_STATUS_UPDATE", null, null, "SITE_TEMPLATE",
                    String.valueOf(tpl.getId()), "切换模板状态为 " + normalized,
                    Map.of("code", tpl.getCode(), "status", normalized)
            );
            return toAdminResponse(tpl);
        });
    }

    public List<ContentVersionItemResponse> listTemplateVersions(Long templateId) {
        SiteTemplate tpl = templateMapper.selectById(templateId);
        if (tpl == null) throw BusinessException.notFound("模板不存在");
        int latest = tpl.getTemplateVersion() == null ? 1 : tpl.getTemplateVersion();
        return versionMapper.selectList(
                new LambdaQueryWrapper<SiteTemplateVersion>()
                        .eq(SiteTemplateVersion::getTemplateId, templateId)
                        .orderByDesc(SiteTemplateVersion::getVersionNo)
        ).stream().map(v -> {
            ContentVersionItemResponse dto = new ContentVersionItemResponse();
            dto.setId(String.valueOf(v.getId()));
            dto.setVersionNo(v.getVersionNo());
            dto.setTitle(v.getName());
            dto.setPathOrSlug(tpl.getCode() + "@v" + v.getVersionNo());
            dto.setCurrentOnline(v.getVersionNo() == latest);
            dto.setCreateTime(v.getCreateTime());
            return dto;
        }).toList();
    }

    private void insertVersionSnapshot(SiteTemplate tpl, Long operatorId, LocalDateTime now) {
        SiteTemplateVersion ver = new SiteTemplateVersion();
        ver.setTemplateId(tpl.getId());
        ver.setVersionNo(tpl.getTemplateVersion());
        ver.setName(tpl.getName());
        ver.setIndustry(tpl.getIndustry());
        ver.setDescription(tpl.getDescription());
        ver.setThemeConfigJson(tpl.getThemeConfigJson());
        ver.setPagesSnapshotJson(tpl.getPagesSnapshotJson());
        ver.setCreateUserId(operatorId);
        ver.setUpdateUserId(operatorId);
        ver.setCreateTime(now);
        ver.setUpdateTime(now);
        ver.setIsDeleted(0);
        versionMapper.insert(ver);
    }

    private void validateJsonObject(String raw, String label) {
        try {
            JsonNode n = objectMapper.readTree(raw);
            if (!n.isObject()) throw BusinessException.badRequest(label + "必须为 JSON 对象");
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest(label + " JSON 格式无效");
        }
    }

    private void validateJsonArray(String raw, String label) {
        try {
            JsonNode n = objectMapper.readTree(raw);
            if (!n.isArray() || n.isEmpty()) throw BusinessException.badRequest(label + "必须为非空 JSON 数组");
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest(label + " JSON 格式无效");
        }
    }

    private SiteTemplateResponse toAdminResponse(SiteTemplate tpl) {
        SiteTemplateResponse dto = new SiteTemplateResponse();
        dto.setId(String.valueOf(tpl.getId()));
        dto.setCode(tpl.getCode());
        dto.setName(tpl.getName());
        dto.setIndustry(tpl.getIndustry());
        dto.setDescription(tpl.getDescription());
        dto.setDefaultTemplate(tpl.getIsDefault() != null && tpl.getIsDefault() == 1);
        dto.setTemplateVersion(tpl.getTemplateVersion() == null ? 1 : tpl.getTemplateVersion());
        dto.setStatus(tpl.getStatus());
        dto.setThemeConfigJson(tpl.getThemeConfigJson());
        dto.setPagesSnapshotJson(tpl.getPagesSnapshotJson());
        dto.setUpdateTime(tpl.getUpdateTime());
        return dto;
    }
}
