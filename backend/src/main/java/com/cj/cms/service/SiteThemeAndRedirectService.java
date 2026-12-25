package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.CopySiteThemeRequest;
import com.cj.cms.dto.CopySiteThemeResponse;
import com.cj.cms.dto.CreateSiteRedirectRequest;
import com.cj.cms.dto.PublicRedirectLookupResponse;
import com.cj.cms.dto.SaveThemePresetRequest;
import com.cj.cms.dto.SiteRedirectResponse;
import com.cj.cms.dto.SiteThemePresetResponse;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SiteRedirect;
import com.cj.cms.entity.SiteThemePreset;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SiteRedirectMapper;
import com.cj.cms.mapper.SiteThemePresetMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 站点主题预设管理与页面路径重定向服务（Issues #26、#27 · Q1、Q33）。
 */
@Service
public class SiteThemeAndRedirectService {

    private static final Logger log = LoggerFactory.getLogger(SiteThemeAndRedirectService.class);

    private final SiteMapper siteMapper;
    private final SitePageMapper sitePageMapper;
    private final SiteThemePresetMapper themePresetMapper;
    private final SiteRedirectMapper redirectMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteThemeAndRedirectService(
            SiteMapper siteMapper,
            SitePageMapper sitePageMapper,
            SiteThemePresetMapper themePresetMapper,
            SiteRedirectMapper redirectMapper,
            MediaAssetMapper mediaAssetMapper,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.sitePageMapper = sitePageMapper;
        this.themePresetMapper = themePresetMapper;
        this.redirectMapper = redirectMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询站点主题预设列表；若站点尚未建立预设，自动将当前线上主题初始化为第一条启用预设。
     */
    public List<SiteThemePresetResponse> listThemePresets(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);

        List<SiteThemePreset> presets = themePresetMapper.selectList(
                new LambdaQueryWrapper<SiteThemePreset>()
                        .eq(SiteThemePreset::getSiteId, site.getId())
                        .eq(SiteThemePreset::getWorkspaceId, workspaceId)
                        .orderByDesc(SiteThemePreset::getIsActive)
                        .orderByDesc(SiteThemePreset::getUpdateTime)
                        .orderByDesc(SiteThemePreset::getId)
        );
        if (presets.isEmpty()) {
            SiteThemePreset seeded = transactionTemplate.execute(status -> {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                SiteThemePreset preset = new SiteThemePreset();
                preset.setWorkspaceId(workspaceId);
                preset.setSiteId(site.getId());
                preset.setName("默认启用主题");
                preset.setThemeConfigJson(site.getThemeConfigJson() == null || site.getThemeConfigJson().isBlank()
                        ? "{\"primaryColor\":\"#0f4c81\",\"accentColor\":\"#d97706\",\"surfaceColor\":\"#ffffff\",\"fontFamily\":\"Inter, sans-serif\"}"
                        : site.getThemeConfigJson());
                preset.setIsActive(1);
                preset.setCreateUserId(principal.userId());
                preset.setUpdateUserId(principal.userId());
                preset.setCreateTime(now);
                preset.setUpdateTime(now);
                preset.setIsDeleted(0);
                themePresetMapper.insert(preset);
                return preset;
            });
            return List.of(toThemePresetResponse(seeded));
        }
        return presets.stream().map(this::toThemePresetResponse).toList();
    }

    /**
     * 仅保存新的主题预设（未启用），绝不改变站点线上主题或访客展示效果（Issue #26）。
     */
    public SiteThemePresetResponse createThemePreset(
            Long siteId,
            SaveThemePresetRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = SitePagePublishService.sanitizePlainText(request.getName().trim());
        if (name.isBlank()) {
            throw BusinessException.badRequest("主题预设名称不能为空");
        }
        String cleanThemeJson = validateAndNormalizeThemeJson(request.getThemeConfigJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            ensureInitialActivePresetExists(site, workspaceId, principal.userId());
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            SiteThemePreset preset = new SiteThemePreset();
            preset.setWorkspaceId(workspaceId);
            preset.setSiteId(site.getId());
            preset.setName(name);
            preset.setThemeConfigJson(cleanThemeJson);
            preset.setIsActive(0);
            preset.setCreateUserId(principal.userId());
            preset.setUpdateUserId(principal.userId());
            preset.setCreateTime(now);
            preset.setUpdateTime(now);
            preset.setIsDeleted(0);
            themePresetMapper.insert(preset);

            log.info("保存站点主题预设成功（未启用）: workspaceId={}, siteId={}, presetId={}, name={}",
                    workspaceId, site.getId(), preset.getId(), name);
            return toThemePresetResponse(preset);
        });
    }

    /**
     * 更新主题预设配置；若预设处于未启用状态，更新不会影响站点线上访客样式（Issue #26）。
     */
    public SiteThemePresetResponse updateThemePreset(
            Long siteId,
            Long presetId,
            SaveThemePresetRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = SitePagePublishService.sanitizePlainText(request.getName().trim());
        if (name.isBlank()) {
            throw BusinessException.badRequest("主题预设名称不能为空");
        }
        String cleanThemeJson = validateAndNormalizeThemeJson(request.getThemeConfigJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteThemePreset preset = findOwnedPreset(presetId, site.getId(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            preset.setName(name);
            preset.setThemeConfigJson(cleanThemeJson);
            preset.setUpdateUserId(principal.userId());
            preset.setUpdateTime(now);
            themePresetMapper.updateById(preset);

            if (preset.getIsActive() != null && preset.getIsActive() == 1) {
                site.setThemeConfigJson(cleanThemeJson);
                site.setUpdateUserId(principal.userId());
                site.setUpdateTime(now);
                siteMapper.updateById(site);
            }
            return toThemePresetResponse(preset);
        });
    }

    /**
     * 启用指定主题预设：更新站点统一主题配置，所有关联页面一致生效且绝不改动任何页面草稿（Issue #26）。
     */
    public SiteThemePresetResponse activateThemePreset(Long siteId, Long presetId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteThemePreset target = findOwnedPreset(presetId, site.getId(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            List<SiteThemePreset> allPresets = themePresetMapper.selectList(
                    new LambdaQueryWrapper<SiteThemePreset>()
                            .eq(SiteThemePreset::getSiteId, site.getId())
                            .eq(SiteThemePreset::getWorkspaceId, workspaceId)
            );
            for (SiteThemePreset item : allPresets) {
                int expectedActive = item.getId().equals(target.getId()) ? 1 : 0;
                if (!Integer.valueOf(expectedActive).equals(item.getIsActive())) {
                    item.setIsActive(expectedActive);
                    item.setUpdateUserId(principal.userId());
                    item.setUpdateTime(now);
                    themePresetMapper.updateById(item);
                }
            }
            target.setIsActive(1);
            target.setUpdateTime(now);

            site.setThemeConfigJson(target.getThemeConfigJson());
            site.setUpdateUserId(principal.userId());
            site.setUpdateTime(now);
            siteMapper.updateById(site);

            log.info("启用站点主题预设成功: workspaceId={}, siteId={}, presetId={}, name={}",
                    workspaceId, site.getId(), target.getId(), target.getName());
            auditLogService.recordIfImpersonating(
                    principal,
                    "THEME_ACTIVATE",
                    site.getId(),
                    "SITE_THEME_PRESET",
                    String.valueOf(target.getId()),
                    Map.of("presetName", target.getName())
            );
            return toThemePresetResponse(target);
        });
    }

    /**
     * 跨站复制主题与有权素材（Issue #33 · Q33、Q39）：
     * - 严格校验源站、目标站及所有待带出素材归属当前工作空间，无权素材一律拒绝；
     * - 在目标站生成独立主题副本，绝不覆盖目标站域名/追踪配置，也不回读源站产品；
     * - 修改目标站副本不影响源站，并返回业务对象重新绑定提示。
     */
    public CopySiteThemeResponse copyThemeFromSite(
            Long targetSiteId,
            CopySiteThemeRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        if (targetSiteId.equals(request.getSourceSiteId())) {
            throw BusinessException.badRequest("来源站点与目标站点不能相同");
        }

        return transactionTemplate.execute(status -> {
            Site sourceSite = findOwnedSite(request.getSourceSiteId(), workspaceId);
            Site targetSite = findOwnedSite(targetSiteId, workspaceId);

            // 校验带出素材全部归属当前工作空间（无权素材不可带出）
            List<String> authorizedMediaIds = new java.util.ArrayList<>();
            if (request.getMediaAssetIds() != null && !request.getMediaAssetIds().isEmpty()) {
                for (Long assetId : request.getMediaAssetIds()) {
                    if (assetId == null) continue;
                    MediaAsset asset = mediaAssetMapper.selectOne(
                            new LambdaQueryWrapper<MediaAsset>()
                                    .eq(MediaAsset::getId, assetId)
                                    .eq(MediaAsset::getWorkspaceId, workspaceId)
                                    .last("LIMIT 1")
                    );
                    if (asset == null) {
                        throw BusinessException.forbidden("存在无权访问的源站素材（ID=" + assetId + "），已阻止跨站带出");
                    }
                    authorizedMediaIds.add(String.valueOf(asset.getId()));
                }
            }

            ensureInitialActivePresetExists(targetSite, workspaceId, principal.userId());
            String cleanThemeJson = validateAndNormalizeThemeJson(sourceSite.getThemeConfigJson());
            String presetName = (request.getPresetName() == null || request.getPresetName().isBlank())
                    ? "复制自 " + sourceSite.getName()
                    : SitePagePublishService.sanitizePlainText(request.getPresetName().trim());
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            SiteThemePreset copied = new SiteThemePreset();
            copied.setWorkspaceId(workspaceId);
            copied.setSiteId(targetSite.getId());
            copied.setName(presetName);
            copied.setThemeConfigJson(cleanThemeJson);
            copied.setIsActive(0);
            copied.setCreateUserId(principal.userId());
            copied.setUpdateUserId(principal.userId());
            copied.setCreateTime(now);
            copied.setUpdateTime(now);
            copied.setIsDeleted(0);
            themePresetMapper.insert(copied);

            if (request.isActivateImmediately()) {
                List<SiteThemePreset> allTarget = themePresetMapper.selectList(
                        new LambdaQueryWrapper<SiteThemePreset>()
                                .eq(SiteThemePreset::getSiteId, targetSite.getId())
                                .eq(SiteThemePreset::getWorkspaceId, workspaceId)
                );
                for (SiteThemePreset item : allTarget) {
                    int active = item.getId().equals(copied.getId()) ? 1 : 0;
                    item.setIsActive(active);
                    item.setUpdateUserId(principal.userId());
                    item.setUpdateTime(now);
                    themePresetMapper.updateById(item);
                }
                copied.setIsActive(1);
                // 仅更新目标站 themeConfigJson，绝不触碰 testDomain、slug、defaultLanguage、timezone 或追踪配置
                targetSite.setThemeConfigJson(cleanThemeJson);
                targetSite.setUpdateUserId(principal.userId());
                targetSite.setUpdateTime(now);
                siteMapper.updateById(targetSite);
            }

            log.info("跨站复制主题成功: workspaceId={}, sourceSiteId={}, targetSiteId={}, mediaCount={}, activated={}",
                    workspaceId, sourceSite.getId(), targetSite.getId(), authorizedMediaIds.size(), request.isActivateImmediately());
            auditLogService.recordIfImpersonating(
                    principal, "THEME_COPY_CROSS_SITE", targetSite.getId(), "SITE_THEME_PRESET",
                    String.valueOf(copied.getId()),
                    Map.of("sourceSiteId", sourceSite.getId(), "mediaCount", authorizedMediaIds.size())
            );

            CopySiteThemeResponse resp = new CopySiteThemeResponse();
            resp.setCreatedPreset(toThemePresetResponse(copied));
            resp.setTargetDomainPreserved(targetSite.getTestDomain());
            resp.setCopiedMediaAssetIds(authorizedMediaIds);
            resp.setRebindPrompts(List.of(
                    "主题样式已独立复制，修改本站点主题不会影响源站点",
                    "目标站点域名（" + targetSite.getTestDomain() + "）与追踪配置已保留未覆盖",
                    "未回读源站点产品或询盘数据，请在目标站点重新绑定产品、分类与联系表单"
            ));
            return resp;
        });
    }

    /**
     * 查询站点已配置的重定向规则列表（Issue #27）。
     */
    public List<SiteRedirectResponse> listRedirects(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteRedirect> list = redirectMapper.selectList(
                new LambdaQueryWrapper<SiteRedirect>()
                        .eq(SiteRedirect::getSiteId, site.getId())
                        .eq(SiteRedirect::getWorkspaceId, workspaceId)
                        .orderByDesc(SiteRedirect::getCreateTime)
                        .orderByDesc(SiteRedirect::getId)
        );
        return list.stream().map(this::toRedirectResponse).toList();
    }

    /**
     * 新增站点重定向规则（仅支持 301/302，拒绝重复源路径、与现有页面冲突及循环跳转，跨站点互不影响，Issue #27）。
     */
    public SiteRedirectResponse createRedirect(
            Long siteId,
            CreateSiteRedirectRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        int statusCode = request.getStatusCode();
        if (statusCode != 301 && statusCode != 302) {
            throw BusinessException.badRequest("重定向状态码仅支持 301 或 302");
        }
        String sourcePath = validateRedirectSourcePath(request.getSourcePath());
        String targetPath = validateRedirectTargetPath(request.getTargetPath());
        if (sourcePath.equals(targetPath)) {
            throw BusinessException.badRequest("源路径与目标路径不能相同，已拒绝自循环重定向");
        }

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);

            // 1. 拒绝同站点重复源路径
            Long existingRedirect = redirectMapper.selectCount(
                    new LambdaQueryWrapper<SiteRedirect>()
                            .eq(SiteRedirect::getSiteId, site.getId())
                            .eq(SiteRedirect::getSourcePath, sourcePath)
            );
            if (existingRedirect != null && existingRedirect > 0L) {
                throw BusinessException.conflict("当前站点已存在相同源路径的重定向规则：" + sourcePath);
            }

            // 2. 拒绝源路径与当前站点现有页面路径冲突
            Long existingPage = sitePageMapper.selectCount(
                    new LambdaQueryWrapper<SitePage>()
                            .eq(SitePage::getSiteId, site.getId())
                            .eq(SitePage::getPath, sourcePath)
            );
            if (existingPage != null && existingPage > 0L) {
                throw BusinessException.conflict("源路径与现有页面路径冲突，请先调整页面路径：" + sourcePath);
            }

            // 3. 检测站内重定向环路（如 A -> B -> A 或 A -> B -> C -> A）
            if (targetPath.startsWith("/")) {
                List<SiteRedirect> siteRedirects = redirectMapper.selectList(
                        new LambdaQueryWrapper<SiteRedirect>()
                                .eq(SiteRedirect::getSiteId, site.getId())
                );
                Map<String, String> graph = new HashMap<>();
                for (SiteRedirect r : siteRedirects) {
                    graph.put(r.getSourcePath(), r.getTargetPath());
                }
                graph.put(sourcePath, targetPath);
                ensureNoRedirectCycle(sourcePath, graph);
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SiteRedirect entity = new SiteRedirect();
            entity.setWorkspaceId(workspaceId);
            entity.setSiteId(site.getId());
            entity.setSourcePath(sourcePath);
            entity.setTargetPath(targetPath);
            entity.setStatusCode(statusCode);
            entity.setCreateUserId(principal.userId());
            entity.setUpdateUserId(principal.userId());
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            entity.setIsDeleted(0);
            redirectMapper.insert(entity);

            log.info("创建站点重定向成功: workspaceId={}, siteId={}, redirectId={}, {} -> {} ({})",
                    workspaceId, site.getId(), entity.getId(), sourcePath, targetPath, statusCode);
            auditLogService.recordIfImpersonating(
                    principal,
                    "REDIRECT_CREATE",
                    site.getId(),
                    "SITE_REDIRECT",
                    String.valueOf(entity.getId()),
                    Map.of("sourcePath", sourcePath, "targetPath", targetPath, "statusCode", statusCode)
            );
            return toRedirectResponse(entity);
        });
    }

    /**
     * 逻辑删除重定向规则（Issue #27）。
     */
    public void deleteRedirect(Long siteId, Long redirectId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteRedirect entity = redirectMapper.selectOne(
                    new LambdaQueryWrapper<SiteRedirect>()
                            .eq(SiteRedirect::getId, redirectId)
                            .eq(SiteRedirect::getSiteId, site.getId())
                            .eq(SiteRedirect::getWorkspaceId, workspaceId)
                            .last("LIMIT 1")
            );
            if (entity == null) {
                throw BusinessException.notFound("重定向规则不存在或无权访问");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            entity.setUpdateUserId(principal.userId());
            entity.setUpdateTime(now);
            redirectMapper.updateById(entity);
            redirectMapper.deleteById(entity.getId());
            auditLogService.recordIfImpersonating(
                    principal,
                    "REDIRECT_DELETE",
                    site.getId(),
                    "SITE_REDIRECT",
                    String.valueOf(entity.getId()),
                    Map.of("sourcePath", entity.getSourcePath(), "targetPath", entity.getTargetPath())
            );
        });
    }

    /**
     * 供公开展示站解析指定域名与路径是否存在生效的 301/302 重定向规则（Issue #27）。
     */
    public Optional<PublicRedirectLookupResponse> resolvePublicRedirect(String rawHost, String rawPath) {
        String host = SitePagePublishService.normalizeHost(rawHost);
        if (host.isEmpty()) {
            return Optional.empty();
        }
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getTestDomain, host)
                        .last("LIMIT 1")
        );
        if (site == null || !site.isPubliclyAvailableAt(LocalDateTime.now(ZoneOffset.UTC))) {
            return Optional.empty();
        }
        String normalizedPath = SitePagePublishService.normalizePath(rawPath);
        SiteRedirect redirect = redirectMapper.selectOne(
                new LambdaQueryWrapper<SiteRedirect>()
                        .eq(SiteRedirect::getSiteId, site.getId())
                        .eq(SiteRedirect::getSourcePath, normalizedPath)
                        .last("LIMIT 1")
        );
        if (redirect == null) {
            return Optional.empty();
        }
        PublicRedirectLookupResponse resp = new PublicRedirectLookupResponse();
        resp.setSourcePath(redirect.getSourcePath());
        resp.setTargetPath(redirect.getTargetPath());
        resp.setStatusCode(redirect.getStatusCode() == null ? 301 : redirect.getStatusCode());
        return Optional.of(resp);
    }

    private void ensureNoRedirectCycle(String startPath, Map<String, String> graph) {
        Set<String> visited = new HashSet<>();
        String current = startPath;
        int maxSteps = graph.size() + 2;
        for (int i = 0; i < maxSteps; i++) {
            if (!visited.add(current)) {
                throw BusinessException.badRequest("检测到循环重定向（路径环路），已拒绝保存");
            }
            String next = graph.get(current);
            if (next == null || !next.startsWith("/")) {
                return;
            }
            current = next;
        }
        throw BusinessException.badRequest("重定向链路过长或存在环路，已拒绝保存");
    }

    private void ensureInitialActivePresetExists(Site site, Long workspaceId, Long userId) {
        Long count = themePresetMapper.selectCount(
                new LambdaQueryWrapper<SiteThemePreset>()
                        .eq(SiteThemePreset::getSiteId, site.getId())
                        .eq(SiteThemePreset::getWorkspaceId, workspaceId)
        );
        if (count != null && count > 0L) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SiteThemePreset preset = new SiteThemePreset();
        preset.setWorkspaceId(workspaceId);
        preset.setSiteId(site.getId());
        preset.setName("默认启用主题");
        preset.setThemeConfigJson(site.getThemeConfigJson() == null || site.getThemeConfigJson().isBlank()
                ? "{\"primaryColor\":\"#0f4c81\",\"accentColor\":\"#d97706\",\"surfaceColor\":\"#ffffff\",\"fontFamily\":\"Inter, sans-serif\"}"
                : site.getThemeConfigJson());
        preset.setIsActive(1);
        preset.setCreateUserId(userId);
        preset.setUpdateUserId(userId);
        preset.setCreateTime(now);
        preset.setUpdateTime(now);
        preset.setIsDeleted(0);
        themePresetMapper.insert(preset);
    }

    private String validateAndNormalizeThemeJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw BusinessException.badRequest("主题配置不能为空");
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isObject()) {
                throw BusinessException.badRequest("主题配置必须为 JSON 对象");
            }
            ObjectNode out = objectMapper.createObjectNode();
            copySanitizedThemeField(root, out, "primaryColor", "#0f4c81");
            copySanitizedThemeField(root, out, "accentColor", "#d97706");
            copySanitizedThemeField(root, out, "surfaceColor", "#ffffff");
            copySanitizedThemeField(root, out, "fontFamily", "Inter, sans-serif");
            if (root.has("radius") && root.get("radius").isTextual()) {
                out.put("radius", SitePagePublishService.sanitizePlainText(root.get("radius").asText().trim()));
            }
            return objectMapper.writeValueAsString(out);
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("主题配置 JSON 格式无效");
        }
    }

    private void copySanitizedThemeField(JsonNode root, ObjectNode out, String key, String defaultVal) {
        String val = root.path(key).isTextual() ? root.path(key).asText().trim() : defaultVal;
        val = SitePagePublishService.sanitizePlainText(val).replace(";", "").replace("{", "").replace("}", "");
        if (val.isBlank()) {
            val = defaultVal;
        }
        out.put(key, val);
    }

    private String validateRedirectSourcePath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw BusinessException.badRequest("请输入有效的重定向源路径");
        }
        String trimmed = rawPath.trim();
        if (trimmed.contains(" ") || trimmed.contains("\t") || trimmed.contains("\n") || trimmed.contains("?")) {
            throw BusinessException.badRequest("重定向源路径不能包含空格或查询参数");
        }
        String normalized = SitePagePublishService.normalizePath(trimmed);
        if (normalized.startsWith("/api/") || normalized.equals("/api") || normalized.startsWith("/_next")) {
            throw BusinessException.badRequest("源路径不能使用系统保留前缀：" + normalized);
        }
        return normalized;
    }

    private String validateRedirectTargetPath(String rawTarget) {
        if (rawTarget == null || rawTarget.isBlank()) {
            throw BusinessException.badRequest("请输入有效的重定向目标路径");
        }
        String trimmed = rawTarget.trim();
        if (trimmed.contains(" ") || trimmed.contains("\t") || trimmed.contains("\n") || trimmed.contains("\r")) {
            throw BusinessException.badRequest("目标路径不能包含空白或控制字符");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:")) {
            throw BusinessException.badRequest("目标路径协议不安全");
        }
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return trimmed;
        }
        return SitePagePublishService.normalizePath(trimmed);
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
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

    private SiteThemePreset findOwnedPreset(Long presetId, Long siteId, Long workspaceId) {
        SiteThemePreset preset = themePresetMapper.selectOne(
                new LambdaQueryWrapper<SiteThemePreset>()
                        .eq(SiteThemePreset::getId, presetId)
                        .eq(SiteThemePreset::getSiteId, siteId)
                        .eq(SiteThemePreset::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (preset == null) {
            throw BusinessException.notFound("主题预设不存在或无权访问");
        }
        return preset;
    }

    private SiteThemePresetResponse toThemePresetResponse(SiteThemePreset preset) {
        SiteThemePresetResponse resp = new SiteThemePresetResponse();
        resp.setId(String.valueOf(preset.getId()));
        resp.setSiteId(String.valueOf(preset.getSiteId()));
        resp.setName(preset.getName());
        resp.setThemeConfigJson(preset.getThemeConfigJson());
        resp.setActive(preset.getIsActive() != null && preset.getIsActive() == 1);
        resp.setUpdateTime(preset.getUpdateTime());
        return resp;
    }

    private SiteRedirectResponse toRedirectResponse(SiteRedirect entity) {
        SiteRedirectResponse resp = new SiteRedirectResponse();
        resp.setId(String.valueOf(entity.getId()));
        resp.setSiteId(String.valueOf(entity.getSiteId()));
        resp.setSourcePath(entity.getSourcePath());
        resp.setTargetPath(entity.getTargetPath());
        resp.setStatusCode(entity.getStatusCode() == null ? 301 : entity.getStatusCode());
        resp.setCreateTime(entity.getCreateTime());
        return resp;
    }
}
