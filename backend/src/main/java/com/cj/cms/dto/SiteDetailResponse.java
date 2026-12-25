package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站点管理详情视图对象，包含独立主题配置与可编辑页面草稿列表。
 */
public class SiteDetailResponse {

    /** 站点基础摘要信息，非空 */
    private SiteSummaryResponse site;

    /** 站点独立主题配置副本 JSON，非空 */
    private String themeConfigJson;

    /** 站点页面草稿列表，按 sortOrder 升序排列 */
    private List<SitePageSummary> pages;

    public SiteSummaryResponse getSite() {
        return site;
    }

    public void setSite(SiteSummaryResponse site) {
        this.site = site;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public List<SitePageSummary> getPages() {
        return pages;
    }

    public void setPages(List<SitePageSummary> pages) {
        this.pages = pages;
    }

    /**
     * 站点页面摘要信息。
     */
    public static class SitePageSummary {

        /** 页面主键 ID（字符串格式），非空 */
        private String id;

        /** 页面标识，如 home、products、about、contact */
        private String pageKey;

        /** 页面标题，非空 */
        private String title;

        /** 页面访问路径，如 /、/products */
        private String path;

        /** 是否首页 */
        private boolean home;

        /** 页面发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
        private String publishStatus;

        /** 当前线上发布版本号，0 表示尚未发布 */
        private int publishedVersionNo;

        /** 草稿包含的区块数量，单位：个 */
        private int draftBlockCount;

        /** 页面展示排序 */
        private int sortOrder;

        /** 最近一次发布时间（UTC），未发布时为空 */
        private LocalDateTime lastPublishedTime;

        /** 最近修改时间（UTC） */
        private LocalDateTime updateTime;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getPageKey() {
            return pageKey;
        }

        public void setPageKey(String pageKey) {
            this.pageKey = pageKey;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public boolean isHome() {
            return home;
        }

        public void setHome(boolean home) {
            this.home = home;
        }

        public String getPublishStatus() {
            return publishStatus;
        }

        public void setPublishStatus(String publishStatus) {
            this.publishStatus = publishStatus;
        }

        public int getPublishedVersionNo() {
            return publishedVersionNo;
        }

        public void setPublishedVersionNo(int publishedVersionNo) {
            this.publishedVersionNo = publishedVersionNo;
        }

        public int getDraftBlockCount() {
            return draftBlockCount;
        }

        public void setDraftBlockCount(int draftBlockCount) {
            this.draftBlockCount = draftBlockCount;
        }

        public int getSortOrder() {
            return sortOrder;
        }

        public void setSortOrder(int sortOrder) {
            this.sortOrder = sortOrder;
        }

        public LocalDateTime getLastPublishedTime() {
            return lastPublishedTime;
        }

        public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
            this.lastPublishedTime = lastPublishedTime;
        }

        public LocalDateTime getUpdateTime() {
            return updateTime;
        }

        public void setUpdateTime(LocalDateTime updateTime) {
            this.updateTime = updateTime;
        }
    }
}
