package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.PageSharedOverrideResponse;
import com.cj.cms.dto.SaveSharedBlockRequest;
import com.cj.cms.dto.SiteSharedBlockResponse;
import com.cj.cms.dto.UpdatePageSharedOverrideRequest;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SitePageSharedOverride;
import com.cj.cms.entity.SiteSharedBlock;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SitePageSharedOverrideMapper;
import com.cj.cms.mapper.SiteSharedBlockMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 全站公共区块（共享页眉/页脚）与单页隐藏/解除关联覆盖服务（Issue #31 · Q38）。
 */
@Service
public class SiteSharedBlockService {

    private static final Logger log = LoggerFactory.getLogger(SiteSharedBlockService.class);
    private static final Set<String> VALID_SLOTS = Set.of("header", "footer");
    private static final Set<String> VALID_MODES = Set.of("FOLLOW", "HIDDEN", "DETACHED");
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SiteMapper siteMapper;
    private final SitePageMapper pageMapper;
    private final SiteSharedBlockMapper sharedBlockMapper;
    private final SitePageSharedOverrideMapper overrideMapper;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteSharedBlockService(
            SiteMapper siteMapper,
            SitePageMapper pageMapper,
            SiteSharedBlockMapper sharedBlockMapper,
            SitePageSharedOverrideMapper overrideMapper,
            SiteCacheRevalidationService siteCacheRevalidationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.pageMapper = pageMapper;
        this.sharedBlockMapper = sharedBlockMapper;
        this.overrideMapper = overrideMapper;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询站点公共区块列表（缺失 header/footer 时自动初始化默认插槽）。
     */
    public List<SiteSharedBlockResponse> listSharedBlocks(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        List<SiteSharedBlock> existing = sharedBlockMapper.selectList(
                new LambdaQueryWrapper<SiteSharedBlock>()
                        .eq(SiteSharedBlock::getSiteId, site.getId())
                        .eq(SiteSharedBlock::getWorkspaceId, workspaceId)
                        .orderByAsc(SiteSharedBlock::getSlotKey)
        );
        boolean hasHeader = existing.stream().anyMatch(b -> "header".equals(b.getSlotKey()));
        boolean hasFooter = existing.stream().anyMatch(b -> "footer".equals(b.getSlotKey()));
        if (!hasHeader || !hasFooter) {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                if (!hasHeader) {
                    SiteSharedBlock h = buildDefaultSlot(site, workspaceId, "header", "全站页眉",
                            "{\"brandLabel\":\"" + escapeJson(site.getName()) + "\",\"ctaText\":\"Contact Us\",\"ctaHref\":\"/contact\",\"announcement\":\"\"}",
                            principal.userId(), now);
                    sharedBlockMapper.insert(h);
                }
                if (!hasFooter) {
                    SiteSharedBlock f = buildDefaultSlot(site, workspaceId, "footer", "全站页脚",
                            "{\"footerNote\":\"© " + escapeJson(site.getName()) + "\",\"showContactLink\":true}",
                            principal.userId(), now);
                    sharedBlockMapper.insert(f);
                }
            });
            existing = sharedBlockMapper.selectList(
                    new LambdaQueryWrapper<SiteSharedBlock>()
                            .eq(SiteSharedBlock::getSiteId, site.getId())
                            .eq(SiteSharedBlock::getWorkspaceId, workspaceId)
                            .orderByAsc(SiteSharedBlock::getSlotKey)
            );
        }
        return existing.stream().map(this::toResponse).toList();
    }

    /**
     * 更新全站公共区块草稿（发布前不影响线上访客）。
     */
    public SiteSharedBlockResponse updateSharedBlockDraft(
            Long siteId,
            String rawSlotKey,
            SaveSharedBlockRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String slotKey = validateSlot(rawSlotKey);
        String name = SitePagePublishService.sanitizePlainText(request.getName().trim());
        String cleanConfig = sanitizeConfigJson(request.getDraftConfigJson());

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteSharedBlock block = findOrSeedSlot(site, workspaceId, slotKey, principal.userId());
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            block.setName(name);
            block.setDraftConfigJson(cleanConfig);
            block.setUpdateUserId(principal.userId());
            block.setUpdateTime(now);
            sharedBlockMapper.updateById(block);
            return toResponse(block);
        });
    }

    /**
     * 发布全站公共区块：所有 FOLLOW 页面自动同步生效，DETACHED 页面保持独立。
     */
    public SiteSharedBlockResponse publishSharedBlock(
            Long siteId,
            String rawSlotKey,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String slotKey = validateSlot(rawSlotKey);

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SiteSharedBlock block = findOrSeedSlot(site, workspaceId, slotKey, principal.userId());
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            int nextVer = (block.getPublishedVersionNo() == null ? 0 : block.getPublishedVersionNo()) + 1;
            block.setPublishedConfigJson(block.getDraftConfigJson());
            block.setPublishStatus(STATUS_PUBLISHED);
            block.setPublishedVersionNo(nextVer);
            block.setLastPublishedTime(now);
            block.setUpdateUserId(principal.userId());
            block.setUpdateTime(now);
            sharedBlockMapper.updateById(block);

            log.info("全站公共区块发布成功: workspaceId={}, siteId={}, slot={}, versionNo={}",
                    workspaceId, site.getId(), slotKey, nextVer);
            auditLogService.recordIfImpersonating(
                    principal, "SHARED_BLOCK_PUBLISH", site.getId(), "SITE_SHARED_BLOCK",
                    String.valueOf(block.getId()), Map.of("slotKey", slotKey, "versionNo", nextVer)
            );
            siteCacheRevalidationService.bumpSiteCacheEpoch(
                    workspaceId, site.getId(), "SHARED_BLOCK_PUBLISH", List.of("/", "/products", "/articles")
            );
            return toResponse(block);
        });
    }

    /**
     * 查询单页对 header/footer 的覆盖配置（默认 FOLLOW）。
     */
    public List<PageSharedOverrideResponse> listPageOverrides(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        List<SitePageSharedOverride> rows = overrideMapper.selectList(
                new LambdaQueryWrapper<SitePageSharedOverride>()
                        .eq(SitePageSharedOverride::getSiteId, site.getId())
                        .eq(SitePageSharedOverride::getPageId, page.getId())
        );
        List<PageSharedOverrideResponse> result = new ArrayList<>();
        for (String slot : List.of("header", "footer")) {
            SitePageSharedOverride match = rows.stream().filter(r -> slot.equals(r.getSlotKey())).findFirst().orElse(null);
            PageSharedOverrideResponse dto = new PageSharedOverrideResponse();
            dto.setPageId(String.valueOf(page.getId()));
            dto.setSlotKey(slot);
            dto.setOverrideMode(match == null ? "FOLLOW" : match.getOverrideMode());
            dto.setDetachedConfigJson(match == null ? null : match.getDetachedConfigJson());
            result.add(dto);
        }
        return result;
    }

    /**
     * 更新单页公共区块覆盖模式：
     * - FOLLOW：恢复跟随全站公共区块（即使曾被隐藏，恢复后立即同步最新公共区块）；
     * - HIDDEN：仅隐藏本页公共区块，不解除关联；
     * - DETACHED：解除关联并保存本页独立配置，后续全站公共区块更新不覆盖本页。
     */
    public PageSharedOverrideResponse updatePageOverride(
            Long siteId,
            Long pageId,
            String rawSlotKey,
            UpdatePageSharedOverrideRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String slotKey = validateSlot(rawSlotKey);
        String mode = request.getOverrideMode().trim().toUpperCase(Locale.ROOT);
        if (!VALID_MODES.contains(mode)) {
            throw BusinessException.badRequest("不支持的覆盖模式：" + mode);
        }

        return transactionTemplate.execute(status -> {
            Site site = findOwnedSite(siteId, workspaceId);
            SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            String detachedConfig = null;
            if ("DETACHED".equals(mode)) {
                if (request.getDetachedConfigJson() != null && !request.getDetachedConfigJson().isBlank()) {
                    detachedConfig = sanitizeConfigJson(request.getDetachedConfigJson());
                } else {
                    SiteSharedBlock shared = findOrSeedSlot(site, workspaceId, slotKey, principal.userId());
                    detachedConfig = shared.getPublishedConfigJson() != null
                            ? shared.getPublishedConfigJson()
                            : shared.getDraftConfigJson();
                }
            }

            SitePageSharedOverride existing = overrideMapper.selectOne(
                    new LambdaQueryWrapper<SitePageSharedOverride>()
                            .eq(SitePageSharedOverride::getSiteId, site.getId())
                            .eq(SitePageSharedOverride::getPageId, page.getId())
                            .eq(SitePageSharedOverride::getSlotKey, slotKey)
                            .last("LIMIT 1")
            );
            if (existing == null) {
                existing = new SitePageSharedOverride();
                existing.setWorkspaceId(workspaceId);
                existing.setSiteId(site.getId());
                existing.setPageId(page.getId());
                existing.setSlotKey(slotKey);
                existing.setOverrideMode(mode);
                existing.setDetachedConfigJson(detachedConfig);
                existing.setCreateUserId(principal.userId());
                existing.setUpdateUserId(principal.userId());
                existing.setCreateTime(now);
                existing.setUpdateTime(now);
                existing.setIsDeleted(0);
                overrideMapper.insert(existing);
            } else {
                existing.setOverrideMode(mode);
                existing.setDetachedConfigJson(detachedConfig);
                existing.setUpdateUserId(principal.userId());
                existing.setUpdateTime(now);
                overrideMapper.updateById(existing);
            }

            PageSharedOverrideResponse dto = new PageSharedOverrideResponse();
            dto.setPageId(String.valueOf(page.getId()));
            dto.setSlotKey(slotKey);
            dto.setOverrideMode(existing.getOverrideMode());
            dto.setDetachedConfigJson(existing.getDetachedConfigJson());
            return dto;
        });
    }

    /** 供公开页面解析单个页面的有效公共页眉/页脚配置（区分 FOLLOW / HIDDEN / DETACHED）。 */
    public ResolvedSharedSlots resolvePublicSharedSlots(Long siteId, Long pageId) {
        List<SiteSharedBlock> publishedBlocks = sharedBlockMapper.selectList(
                new LambdaQueryWrapper<SiteSharedBlock>()
                        .eq(SiteSharedBlock::getSiteId, siteId)
                        .eq(SiteSharedBlock::getPublishStatus, STATUS_PUBLISHED)
        );
        List<SitePageSharedOverride> overrides = overrideMapper.selectList(
                new LambdaQueryWrapper<SitePageSharedOverride>()
                        .eq(SitePageSharedOverride::getSiteId, siteId)
                        .eq(SitePageSharedOverride::getPageId, pageId)
        );
        SlotResult header = resolveSlot("header", publishedBlocks, overrides);
        SlotResult footer = resolveSlot("footer", publishedBlocks, overrides);
        return new ResolvedSharedSlots(header.configJson, header.hidden, footer.configJson, footer.hidden);
    }

    public record ResolvedSharedSlots(String headerJson, boolean headerHidden, String footerJson, boolean footerHidden) {}
    private record SlotResult(String configJson, boolean hidden) {}

    private SlotResult resolveSlot(String slotKey, List<SiteSharedBlock> blocks, List<SitePageSharedOverride> overrides) {
        SitePageSharedOverride ov = overrides.stream().filter(o -> slotKey.equals(o.getSlotKey())).findFirst().orElse(null);
        if (ov != null) {
            if ("HIDDEN".equals(ov.getOverrideMode())) {
                return new SlotResult(null, true);
            }
            if ("DETACHED".equals(ov.getOverrideMode()) && ov.getDetachedConfigJson() != null) {
                return new SlotResult(ov.getDetachedConfigJson(), false);
            }
        }
        SiteSharedBlock pub = blocks.stream().filter(b -> slotKey.equals(b.getSlotKey())).findFirst().orElse(null);
        return new SlotResult(pub == null ? null : pub.getPublishedConfigJson(), false);
    }

    private SiteSharedBlock findOrSeedSlot(Site site, Long workspaceId, String slotKey, Long userId) {
        SiteSharedBlock existing = sharedBlockMapper.selectOne(
                new LambdaQueryWrapper<SiteSharedBlock>()
                        .eq(SiteSharedBlock::getSiteId, site.getId())
                        .eq(SiteSharedBlock::getSlotKey, slotKey)
                        .last("LIMIT 1")
        );
        if (existing != null) return existing;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String defaultName = "header".equals(slotKey) ? "全站页眉" : "全站页脚";
        String defaultJson = "header".equals(slotKey)
                ? "{\"brandLabel\":\"" + escapeJson(site.getName()) + "\",\"ctaText\":\"Contact Us\",\"ctaHref\":\"/contact\"}"
                : "{\"footerNote\":\"© " + escapeJson(site.getName()) + "\"}";
        SiteSharedBlock created = buildDefaultSlot(site, workspaceId, slotKey, defaultName, defaultJson, userId, now);
        sharedBlockMapper.insert(created);
        return created;
    }

    private SiteSharedBlock buildDefaultSlot(
            Site site, Long workspaceId, String slotKey, String name, String json, Long userId, LocalDateTime now
    ) {
        SiteSharedBlock sb = new SiteSharedBlock();
        sb.setWorkspaceId(workspaceId);
        sb.setSiteId(site.getId());
        sb.setSlotKey(slotKey);
        sb.setName(name);
        sb.setDraftConfigJson(json);
        sb.setPublishedConfigJson(null);
        sb.setPublishStatus("DRAFT");
        sb.setPublishedVersionNo(0);
        sb.setCreateUserId(userId);
        sb.setUpdateUserId(userId);
        sb.setCreateTime(now);
        sb.setUpdateTime(now);
        sb.setIsDeleted(0);
        return sb;
    }

    private String sanitizeConfigJson(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isObject()) {
                throw BusinessException.badRequest("公共区块配置必须为 JSON 对象");
            }
            return objectMapper.writeValueAsString(sanitizeObject((ObjectNode) root));
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("公共区块配置 JSON 格式无效");
        }
    }

    private ObjectNode sanitizeObject(ObjectNode node) {
        ObjectNode out = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> it = node.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> e = it.next();
            out.set(e.getKey(), sanitizeNode(e.getKey(), e.getValue()));
        }
        return out;
    }

    private JsonNode sanitizeNode(String key, JsonNode val) {
        if (val == null || val.isNull()) return val;
        if (val.isTextual()) {
            String clean = SitePagePublishService.sanitizePlainText(val.asText());
            String lk = key == null ? "" : key.toLowerCase(Locale.ROOT);
            if (lk.contains("href") || lk.contains("url") || lk.contains("link")) {
                clean = SitePagePublishService.sanitizeUrlValue(clean);
            }
            return objectMapper.getNodeFactory().textNode(clean);
        }
        if (val.isArray()) {
            ArrayNode arr = objectMapper.createArrayNode();
            for (JsonNode child : val) arr.add(sanitizeNode(key, child));
            return arr;
        }
        if (val.isObject()) return sanitizeObject((ObjectNode) val);
        return val;
    }

    private String validateSlot(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!VALID_SLOTS.contains(s)) {
            throw BusinessException.badRequest("仅支持 header 或 footer 公共区块");
        }
        return s;
    }

    private String escapeJson(String raw) {
        return raw == null ? "" : raw.replace("\\", "\\\\").replace("\"", "\\\"");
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
        if (site == null) throw BusinessException.notFound("站点不存在或无权访问");
        return site;
    }

    private SitePage findOwnedPage(Long pageId, Long siteId, Long workspaceId) {
        SitePage page = pageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getId, pageId)
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (page == null) throw BusinessException.notFound("页面不存在或无权访问");
        return page;
    }

    private SiteSharedBlockResponse toResponse(SiteSharedBlock sb) {
        SiteSharedBlockResponse dto = new SiteSharedBlockResponse();
        dto.setId(String.valueOf(sb.getId()));
        dto.setSiteId(String.valueOf(sb.getSiteId()));
        dto.setSlotKey(sb.getSlotKey());
        dto.setName(sb.getName());
        dto.setDraftConfigJson(sb.getDraftConfigJson());
        dto.setPublishedConfigJson(sb.getPublishedConfigJson());
        dto.setPublishStatus(sb.getPublishStatus());
        dto.setPublishedVersionNo(sb.getPublishedVersionNo() == null ? 0 : sb.getPublishedVersionNo());
        dto.setLastPublishedTime(sb.getLastPublishedTime());
        dto.setUpdateTime(sb.getUpdateTime());
        return dto;
    }
}
