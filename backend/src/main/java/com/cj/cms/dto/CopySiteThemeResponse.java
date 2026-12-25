package com.cj.cms.dto;

import java.util.List;

/**
 * 跨站复制主题与授权素材结果视图对象（Issue #33 · Q33、Q39）。
 */
public class CopySiteThemeResponse {

    /** 在目标站点生成的独立主题预设副本 */
    private SiteThemePresetResponse createdPreset;

    /** 目标站点保留的原测试域名（绝不被源站覆盖） */
    private String targetDomainPreserved;

    /** 通过权限校验并带出的素材 ID 列表 */
    private List<String> copiedMediaAssetIds;

    /** 提示重新绑定目标站业务对象（产品/表单/文章）的指引列表 */
    private List<String> rebindPrompts;

    public SiteThemePresetResponse getCreatedPreset() { return createdPreset; }
    public void setCreatedPreset(SiteThemePresetResponse createdPreset) { this.createdPreset = createdPreset; }
    public String getTargetDomainPreserved() { return targetDomainPreserved; }
    public void setTargetDomainPreserved(String targetDomainPreserved) { this.targetDomainPreserved = targetDomainPreserved; }
    public List<String> getCopiedMediaAssetIds() { return copiedMediaAssetIds; }
    public void setCopiedMediaAssetIds(List<String> copiedMediaAssetIds) { this.copiedMediaAssetIds = copiedMediaAssetIds; }
    public List<String> getRebindPrompts() { return rebindPrompts; }
    public void setRebindPrompts(List<String> rebindPrompts) { this.rebindPrompts = rebindPrompts; }
}
