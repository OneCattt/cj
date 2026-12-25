package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.SaveWorkspaceBlockRequest;
import com.cj.cms.dto.WorkspaceSavedBlockResponse;
import com.cj.cms.entity.WorkspaceSavedBlock;
import com.cj.cms.mapper.WorkspaceSavedBlockMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 工作空间“我的区块”设计库服务（Issue #32 · Q40）。
 * 仅当前工作空间可见；插入页面生成全新 ID 的独立副本；跨站插入清空源站业务对象绑定并提示重新绑定；删除库中设计不改变任何页面。
 */
@Service
public class WorkspaceBlockLibraryService {

    private static final Set<String> SITE_SPECIFIC_BINDING_KEYS = Set.of(
            "productIds", "productSlugs", "featuredProductId", "productSlug",
            "articleIds", "articleSlugs", "categoryName", "formKey"
    );

    private final WorkspaceSavedBlockMapper savedBlockMapper;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceBlockLibraryService(
            WorkspaceSavedBlockMapper savedBlockMapper,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.savedBlockMapper = savedBlockMapper;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询当前工作空间的“我的区块”共享设计列表（严格按工作空间隔离）。
     */
    public List<WorkspaceSavedBlockResponse> listSavedBlocks(AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        return savedBlockMapper.selectList(
                new LambdaQueryWrapper<WorkspaceSavedBlock>()
                        .eq(WorkspaceSavedBlock::getWorkspaceId, workspaceId)
                        .orderByDesc(WorkspaceSavedBlock::getUpdateTime)
                        .orderByDesc(WorkspaceSavedBlock::getId)
        ).stream().map(b -> toResponse(b, b.getBlockJson(), false, List.of())).toList();
    }

    /**
     * 保存区块设计到当前工作空间“我的区块”库。
     */
    public WorkspaceSavedBlockResponse saveBlock(SaveWorkspaceBlockRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        String name = SitePagePublishService.sanitizePlainText(request.getName().trim());
        if (name.isBlank()) throw BusinessException.badRequest("设计名称不能为空");
        String category = (request.getCategory() == null || request.getCategory().isBlank())
                ? "custom"
                : SitePagePublishService.sanitizePlainText(request.getCategory().trim());

        ObjectNode parsedBlock = parseAndValidateBlock(request.getBlockJson());
        String blockType = parsedBlock.path("type").asText();
        String previewSummary = (request.getPreviewSummary() == null || request.getPreviewSummary().isBlank())
                ? extractPreviewSummary(parsedBlock)
                : SitePagePublishService.sanitizePlainText(request.getPreviewSummary().trim());

        return transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            WorkspaceSavedBlock entity = new WorkspaceSavedBlock();
            entity.setWorkspaceId(workspaceId);
            entity.setSourceSiteId(request.getSourceSiteId());
            entity.setName(name);
            entity.setCategory(category);
            entity.setBlockType(blockType);
            entity.setBlockJson(writeJsonQuiet(parsedBlock));
            entity.setPreviewSummary(previewSummary);
            entity.setCreateUserId(principal.userId());
            entity.setUpdateUserId(principal.userId());
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            entity.setIsDeleted(0);
            savedBlockMapper.insert(entity);
            return toResponse(entity, entity.getBlockJson(), false, List.of());
        });
    }

    /**
     * 从“我的区块”实例化一份独立区块副本用于插入目标页面：
     * 1. 每次调用生成全新 id，插入两次互相独立编辑；
     * 2. 跨站插入（targetSiteId != sourceSiteId）自动清除源站产品/分类/文章/表单绑定并返回重新绑定提示。
     */
    public WorkspaceSavedBlockResponse instantiateForSite(Long savedBlockId, Long targetSiteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        WorkspaceSavedBlock entity = savedBlockMapper.selectOne(
                new LambdaQueryWrapper<WorkspaceSavedBlock>()
                        .eq(WorkspaceSavedBlock::getId, savedBlockId)
                        .eq(WorkspaceSavedBlock::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (entity == null) {
            throw BusinessException.notFound("区块设计不存在或无权访问");
        }

        ObjectNode copy = parseAndValidateBlock(entity.getBlockJson()).deepCopy();
        String prefix = entity.getBlockType().replaceAll("[^a-zA-Z0-9]", "");
        if (prefix.length() > 10) prefix = prefix.substring(0, 10);
        copy.put("id", (prefix.isEmpty() ? "blk" : prefix) + "-" + UUID.randomUUID().toString().substring(0, 8));

        boolean crossSite = targetSiteId != null && entity.getSourceSiteId() != null
                && !targetSiteId.equals(entity.getSourceSiteId());
        List<String> hints = new ArrayList<>();
        boolean requiresRebind = false;
        if (crossSite && copy.has("props") && copy.get("props").isObject()) {
            ObjectNode props = (ObjectNode) copy.get("props");
            for (String key : SITE_SPECIFIC_BINDING_KEYS) {
                if (props.has(key)) {
                    props.remove(key);
                    requiresRebind = true;
                }
            }
            if (requiresRebind || "product-grid".equals(entity.getBlockType())
                    || "product-catalog".equals(entity.getBlockType())
                    || "inquiry-form".equals(entity.getBlockType())) {
                requiresRebind = true;
                hints.add("跨站复用区块已清除源站业务对象绑定，请为目标站点重新选择产品、分类或联系表单");
            }
        }
        return toResponse(entity, writeJsonQuiet(copy), requiresRebind, hints);
    }

    /**
     * 逻辑删除库中区块设计，绝不影响任何已插入该设计的站点页面（#32）。
     */
    public void deleteSavedBlock(Long savedBlockId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            WorkspaceSavedBlock entity = savedBlockMapper.selectOne(
                    new LambdaQueryWrapper<WorkspaceSavedBlock>()
                            .eq(WorkspaceSavedBlock::getId, savedBlockId)
                            .eq(WorkspaceSavedBlock::getWorkspaceId, workspaceId)
                            .last("LIMIT 1")
            );
            if (entity == null) {
                throw BusinessException.notFound("区块设计不存在或无权访问");
            }
            entity.setUpdateUserId(principal.userId());
            entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            savedBlockMapper.updateById(entity);
            savedBlockMapper.deleteById(entity.getId());
        });
    }

    private ObjectNode parseAndValidateBlock(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isObject() || !root.path("type").isTextual() || root.path("type").asText().isBlank()) {
                throw BusinessException.badRequest("区块设计必须为包含 type 字段的 JSON 对象");
            }
            return (ObjectNode) root;
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("区块设计 JSON 格式无效");
        }
    }

    private String extractPreviewSummary(ObjectNode block) {
        JsonNode props = block.path("props");
        for (String key : List.of("headline", "title", "subheadline", "summary")) {
            if (props.path(key).isTextual() && !props.path(key).asText().isBlank()) {
                String text = SitePagePublishService.sanitizePlainText(props.path(key).asText().trim());
                return text.length() > 120 ? text.substring(0, 120) + "..." : text;
            }
        }
        return block.path("type").asText("custom");
    }

    private String writeJsonQuiet(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private WorkspaceSavedBlockResponse toResponse(
            WorkspaceSavedBlock entity,
            String blockJson,
            boolean requiresRebind,
            List<String> hints
    ) {
        WorkspaceSavedBlockResponse dto = new WorkspaceSavedBlockResponse();
        dto.setId(String.valueOf(entity.getId()));
        dto.setWorkspaceId(String.valueOf(entity.getWorkspaceId()));
        dto.setSourceSiteId(entity.getSourceSiteId() == null ? null : String.valueOf(entity.getSourceSiteId()));
        dto.setName(entity.getName());
        dto.setCategory(entity.getCategory());
        dto.setBlockType(entity.getBlockType());
        dto.setBlockJson(blockJson);
        dto.setPreviewSummary(entity.getPreviewSummary());
        dto.setRequiresRebind(requiresRebind);
        dto.setRebindHints(hints);
        dto.setUpdateTime(entity.getUpdateTime());
        return dto;
    }
}
