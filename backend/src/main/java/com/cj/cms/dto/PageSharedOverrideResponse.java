package com.cj.cms.dto;

/**
 * 单页公共区块覆盖配置视图对象（Issue #31）。
 */
public class PageSharedOverrideResponse {

    /** 页面 ID */
    private String pageId;
    /** 插槽：header 或 footer */
    private String slotKey;
    /** 覆盖模式：FOLLOW、HIDDEN、DETACHED */
    private String overrideMode;
    /** DETACHED 模式下的独立配置 JSON */
    private String detachedConfigJson;

    public String getPageId() { return pageId; }
    public void setPageId(String pageId) { this.pageId = pageId; }
    public String getSlotKey() { return slotKey; }
    public void setSlotKey(String slotKey) { this.slotKey = slotKey; }
    public String getOverrideMode() { return overrideMode; }
    public void setOverrideMode(String overrideMode) { this.overrideMode = overrideMode; }
    public String getDetachedConfigJson() { return detachedConfigJson; }
    public void setDetachedConfigJson(String detachedConfigJson) { this.detachedConfigJson = detachedConfigJson; }
}
