package com.cj.cms.dto;

import java.util.List;

/**
 * 授权素材推荐与 AI 背景图积分预估响应（Issue #57 · Q35、Q41）。
 */
public class AiMediaCatalogResponse {

    /** 优先推荐顺序说明：客户实拍素材 -> 授权图库 -> AI 视觉背景 */
    private List<String> priorityOrder;
    /** 客户工作空间已有实拍素材数量 */
    private long customerMediaCount;
    /** 平台内置授权商用图库列表 */
    private List<StockAssetItem> stockAssets;
    /** 单张 AI 背景图消耗积分 */
    private long creditsPerImage;
    /** AI 生成图合规提示 */
    private String aiUsageNotice;

    public List<String> getPriorityOrder() { return priorityOrder; }
    public void setPriorityOrder(List<String> priorityOrder) { this.priorityOrder = priorityOrder; }
    public long getCustomerMediaCount() { return customerMediaCount; }
    public void setCustomerMediaCount(long customerMediaCount) { this.customerMediaCount = customerMediaCount; }
    public List<StockAssetItem> getStockAssets() { return stockAssets; }
    public void setStockAssets(List<StockAssetItem> stockAssets) { this.stockAssets = stockAssets; }
    public long getCreditsPerImage() { return creditsPerImage; }
    public void setCreditsPerImage(long creditsPerImage) { this.creditsPerImage = creditsPerImage; }
    public String getAiUsageNotice() { return aiUsageNotice; }
    public void setAiUsageNotice(String aiUsageNotice) { this.aiUsageNotice = aiUsageNotice; }

    /** 平台内置授权图库条目 */
    public static class StockAssetItem {
        /** 授权素材 ID */
        private String id;
        /** 展示名称 */
        private String title;
        /** 行业分类 */
        private String category;
        /** 素材来源标记：LICENSED_STOCK */
        private String sourceTag;
        /** 授权说明 */
        private String licenseNote;
        /** 预览图片数据地址 */
        private String previewUrl;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getSourceTag() { return sourceTag; }
        public void setSourceTag(String sourceTag) { this.sourceTag = sourceTag; }
        public String getLicenseNote() { return licenseNote; }
        public void setLicenseNote(String licenseNote) { this.licenseNote = licenseNote; }
        public String getPreviewUrl() { return previewUrl; }
        public void setPreviewUrl(String previewUrl) { this.previewUrl = previewUrl; }
    }
}
