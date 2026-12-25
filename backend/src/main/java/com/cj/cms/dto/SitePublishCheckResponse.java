package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 整站发布前依赖与待发布变更检查视图对象（Issue #28 · Q11、Q16）。
 */
public class SitePublishCheckResponse {

    /** 站点 ID */
    private String siteId;

    /** 站点名称 */
    private String siteName;

    /** 存在未上线变更的总项数 */
    private int totalPendingCount;

    /** 未发布或草稿有更新的页面列表 */
    private List<PendingItem> pendingPages;

    /** 未发布或草稿有更新的产品列表 */
    private List<PendingItem> pendingProducts;

    /** 未发布或草稿有更新的文章列表 */
    private List<PendingItem> pendingArticles;

    /** 未发布或草稿有更新的公共区块列表 */
    private List<PendingItem> pendingSharedBlocks;

    /** 未发布或草稿有更新的联系表单列表 */
    private List<PendingItem> pendingForms;

    /** 站点品牌与联系方式是否有未发布修改 */
    private boolean pendingBrand;

    /** 页面引用的未上线依赖清单（供发布前确认联合发布） */
    private List<DependencyItem> unpublishedDependencies;

    /** 最近一次整站发布版本号 */
    private int latestReleaseNo;

    /** 待发布变更单项 */
    public static class PendingItem {
        /** 实体类型：PAGE、PRODUCT、ARTICLE、SHARED_BLOCK、FORM */
        private String entityType;
        /** 实体 ID */
        private String entityId;
        /** 标题或名称 */
        private String title;
        /** 路径或标识 */
        private String pathOrSlug;
        /** 当前发布状态：DRAFT 或 PUBLISHED */
        private String publishStatus;
        /** 最近修改时间 */
        private LocalDateTime updateTime;

        public String getEntityType() { return entityType; }
        public void setEntityType(String entityType) { this.entityType = entityType; }
        public String getEntityId() { return entityId; }
        public void setEntityId(String entityId) { this.entityId = entityId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getPathOrSlug() { return pathOrSlug; }
        public void setPathOrSlug(String pathOrSlug) { this.pathOrSlug = pathOrSlug; }
        public String getPublishStatus() { return publishStatus; }
        public void setPublishStatus(String publishStatus) { this.publishStatus = publishStatus; }
        public LocalDateTime getUpdateTime() { return updateTime; }
        public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    }

    /** 未上线引用依赖项 */
    public static class DependencyItem {
        /** 被引用实体类型：PRODUCT、ARTICLE、SHARED_BLOCK、FORM、MEDIA */
        private String entityType;
        /** 被引用实体 ID */
        private String entityId;
        /** 被引用实体名称 */
        private String title;
        /** 引用来源页面路径 */
        private String referencedByPagePath;
        /** 依赖原因说明 */
        private String reason;
        /** 是否缺失文件等阻断错误（为 true 时无法发布） */
        private boolean blocking;

        public String getEntityType() { return entityType; }
        public void setEntityType(String entityType) { this.entityType = entityType; }
        public String getEntityId() { return entityId; }
        public void setEntityId(String entityId) { this.entityId = entityId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getReferencedByPagePath() { return referencedByPagePath; }
        public void setReferencedByPagePath(String referencedByPagePath) { this.referencedByPagePath = referencedByPagePath; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public boolean isBlocking() { return blocking; }
        public void setBlocking(boolean blocking) { this.blocking = blocking; }
    }

    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }
    public String getSiteName() { return siteName; }
    public void setSiteName(String siteName) { this.siteName = siteName; }
    public int getTotalPendingCount() { return totalPendingCount; }
    public void setTotalPendingCount(int totalPendingCount) { this.totalPendingCount = totalPendingCount; }
    public List<PendingItem> getPendingPages() { return pendingPages; }
    public void setPendingPages(List<PendingItem> pendingPages) { this.pendingPages = pendingPages; }
    public List<PendingItem> getPendingProducts() { return pendingProducts; }
    public void setPendingProducts(List<PendingItem> pendingProducts) { this.pendingProducts = pendingProducts; }
    public List<PendingItem> getPendingArticles() { return pendingArticles; }
    public void setPendingArticles(List<PendingItem> pendingArticles) { this.pendingArticles = pendingArticles; }
    public List<PendingItem> getPendingSharedBlocks() { return pendingSharedBlocks; }
    public void setPendingSharedBlocks(List<PendingItem> pendingSharedBlocks) { this.pendingSharedBlocks = pendingSharedBlocks; }
    public List<PendingItem> getPendingForms() { return pendingForms; }
    public void setPendingForms(List<PendingItem> pendingForms) { this.pendingForms = pendingForms; }
    public boolean isPendingBrand() { return pendingBrand; }
    public void setPendingBrand(boolean pendingBrand) { this.pendingBrand = pendingBrand; }
    public List<DependencyItem> getUnpublishedDependencies() { return unpublishedDependencies; }
    public void setUnpublishedDependencies(List<DependencyItem> unpublishedDependencies) { this.unpublishedDependencies = unpublishedDependencies; }
    public int getLatestReleaseNo() { return latestReleaseNo; }
    public void setLatestReleaseNo(int latestReleaseNo) { this.latestReleaseNo = latestReleaseNo; }
}
