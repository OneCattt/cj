package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作空间“我的区块”设计视图对象及实例化返回结果（Issue #32 · Q40）。
 */
public class WorkspaceSavedBlockResponse {

    /** 设计主键 ID */
    private String id;
    /** 所属工作空间 ID */
    private String workspaceId;
    /** 来源站点 ID，可空 */
    private String sourceSiteId;
    /** 设计名称 */
    private String name;
    /** 分类名称 */
    private String category;
    /** 区块类型 */
    private String blockType;
    /** 区块结构 JSON（实例化时为带全新 ID 的独立副本） */
    private String blockJson;
    /** 预览摘要 */
    private String previewSummary;
    /** 跨站插入时是否需要重新绑定业务数据 */
    private boolean requiresRebind;
    /** 重新绑定提示列表 */
    private List<String> rebindHints;
    /** 更新时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(String workspaceId) { this.workspaceId = workspaceId; }
    public String getSourceSiteId() { return sourceSiteId; }
    public void setSourceSiteId(String sourceSiteId) { this.sourceSiteId = sourceSiteId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getBlockType() { return blockType; }
    public void setBlockType(String blockType) { this.blockType = blockType; }
    public String getBlockJson() { return blockJson; }
    public void setBlockJson(String blockJson) { this.blockJson = blockJson; }
    public String getPreviewSummary() { return previewSummary; }
    public void setPreviewSummary(String previewSummary) { this.previewSummary = previewSummary; }
    public boolean isRequiresRebind() { return requiresRebind; }
    public void setRequiresRebind(boolean requiresRebind) { this.requiresRebind = requiresRebind; }
    public List<String> getRebindHints() { return rebindHints; }
    public void setRebindHints(List<String> rebindHints) { this.rebindHints = rebindHints; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
