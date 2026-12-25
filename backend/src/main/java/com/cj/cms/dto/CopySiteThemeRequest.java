package com.cj.cms.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 跨站复制主题与授权素材的请求参数（Issue #33 · Q33、Q39）。
 */
public class CopySiteThemeRequest {

    /** 来源站点 ID（须归属当前工作空间），非空 */
    @NotNull(message = "请指定来源站点")
    private Long sourceSiteId;

    /** 在目标站点生成的主题预设名称，可选 */
    @Size(max = 128, message = "预设名称不能超过 128 个字符")
    private String presetName;

    /** 需要一并带出的授权素材 ID 列表（仅允许当前工作空间有权访问的素材），可选 */
    private List<Long> mediaAssetIds;

    /** 是否立即在目标站点启用该主题，默认 false（仅保存预设不影响目标站访客） */
    private boolean activateImmediately = false;

    public Long getSourceSiteId() { return sourceSiteId; }
    public void setSourceSiteId(Long sourceSiteId) { this.sourceSiteId = sourceSiteId; }
    public String getPresetName() { return presetName; }
    public void setPresetName(String presetName) { this.presetName = presetName; }
    public List<Long> getMediaAssetIds() { return mediaAssetIds; }
    public void setMediaAssetIds(List<Long> mediaAssetIds) { this.mediaAssetIds = mediaAssetIds; }
    public boolean isActivateImmediately() { return activateImmediately; }
    public void setActivateImmediately(boolean activateImmediately) { this.activateImmediately = activateImmediately; }
}
