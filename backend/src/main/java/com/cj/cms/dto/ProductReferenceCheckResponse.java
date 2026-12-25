package com.cj.cms.dto;

import java.util.List;

/**
 * 产品被页面区块引用检查与安全下架结果视图对象（Issue #30 · Q26）。
 */
public class ProductReferenceCheckResponse {

    /** 产品 ID */
    private String productId;

    /** 产品名称 */
    private String productName;

    /** 产品 slug */
    private String productSlug;

    /** 当前发布状态 */
    private String publishStatus;

    /** 引用该产品的页面区块清单 */
    private List<ProductReferenceItem> references;

    /** 确认安全下架后被移除的空区块数量 */
    private int removedEmptyBlockCount;

    /** 确认安全下架后解除绑定的区块数量 */
    private int updatedBlockCount;

    /** 单条页面区块引用记录 */
    public static class ProductReferenceItem {
        /** 页面 ID */
        private String pageId;
        /** 页面标题 */
        private String pageTitle;
        /** 页面路径 */
        private String pagePath;
        /** 区块 ID */
        private String blockId;
        /** 区块类型 */
        private String blockType;
        /** 引用范围：PUBLISHED 或 DRAFT */
        private String scope;
        /** 下架后该区块是否成为无商品的空区块（唯一商品规则） */
        private boolean soleProduct;

        public String getPageId() { return pageId; }
        public void setPageId(String pageId) { this.pageId = pageId; }
        public String getPageTitle() { return pageTitle; }
        public void setPageTitle(String pageTitle) { this.pageTitle = pageTitle; }
        public String getPagePath() { return pagePath; }
        public void setPagePath(String pagePath) { this.pagePath = pagePath; }
        public String getBlockId() { return blockId; }
        public void setBlockId(String blockId) { this.blockId = blockId; }
        public String getBlockType() { return blockType; }
        public void setBlockType(String blockType) { this.blockType = blockType; }
        public String getScope() { return scope; }
        public void setScope(String scope) { this.scope = scope; }
        public boolean isSoleProduct() { return soleProduct; }
        public void setSoleProduct(boolean soleProduct) { this.soleProduct = soleProduct; }
    }

    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }
    public String getProductSlug() { return productSlug; }
    public void setProductSlug(String productSlug) { this.productSlug = productSlug; }
    public String getPublishStatus() { return publishStatus; }
    public void setPublishStatus(String publishStatus) { this.publishStatus = publishStatus; }
    public List<ProductReferenceItem> getReferences() { return references; }
    public void setReferences(List<ProductReferenceItem> references) { this.references = references; }
    public int getRemovedEmptyBlockCount() { return removedEmptyBlockCount; }
    public void setRemovedEmptyBlockCount(int removedEmptyBlockCount) { this.removedEmptyBlockCount = removedEmptyBlockCount; }
    public int getUpdatedBlockCount() { return updatedBlockCount; }
    public void setUpdatedBlockCount(int updatedBlockCount) { this.updatedBlockCount = updatedBlockCount; }
}
