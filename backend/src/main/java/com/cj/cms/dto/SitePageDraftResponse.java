package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 站点页面草稿详情视图对象，仅限已登录且归属对应工作空间的账号读取（Q6、Q48）。
 */
public class SitePageDraftResponse {

    /** 页面主键 ID（字符串格式），非空 */
    private String id;

    /** 所属站点 ID（字符串格式），非空 */
    private String siteId;

    /** 站点名称，非空 */
    private String siteName;

    /** 站点测试子域名，非空 */
    private String testDomain;

    /** 站点独立主题配置 JSON，非空 */
    private String themeConfigJson;

    /** 页面标识，如 home、products */
    private String pageKey;

    /** 草稿页面标题，非空 */
    private String title;

    /** 已发布页面标题快照，未发布时为空 */
    private String publishedTitle;

    /** 访问路径，如 /、/products */
    private String path;

    /** 是否首页 */
    private boolean home;

    /** 页面发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 当前线上版本号，0 表示尚未发布 */
    private int publishedVersionNo;

    /** 当前草稿乐观锁版本号（每次保存递增，#24） */
    private int draftVersion;

    /** 草稿区块结构 JSON，非空 */
    private String draftBlocksJson;

    /** 最近一次发布时间（UTC），未发布时为空 */
    private LocalDateTime lastPublishedTime;

    /** 最近一次保存草稿时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public String getTestDomain() {
        return testDomain;
    }

    public void setTestDomain(String testDomain) {
        this.testDomain = testDomain;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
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

    public String getPublishedTitle() {
        return publishedTitle;
    }

    public void setPublishedTitle(String publishedTitle) {
        this.publishedTitle = publishedTitle;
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

    public int getDraftVersion() {
        return draftVersion;
    }

    public void setDraftVersion(int draftVersion) {
        this.draftVersion = draftVersion;
    }

    public String getDraftBlocksJson() {
        return draftBlocksJson;
    }

    public void setDraftBlocksJson(String draftBlocksJson) {
        this.draftBlocksJson = draftBlocksJson;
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
