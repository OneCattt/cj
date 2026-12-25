package com.cj.cms.dto;

/**
 * 确认安全下架产品的请求参数（Issue #30 · Q26）。
 */
public class SafeUnpublishProductRequest {

    /** 是否已确认解除全部页面引用并自动移除唯一商品空区块 */
    private boolean confirmUnbindReferences;

    public boolean isConfirmUnbindReferences() { return confirmUnbindReferences; }
    public void setConfirmUnbindReferences(boolean confirmUnbindReferences) { this.confirmUnbindReferences = confirmUnbindReferences; }
}
