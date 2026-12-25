package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 站点摘要视图对象，用于工作台站点列表、站点切换器与建站响应。
 */
public class SiteSummaryResponse {

    /** 站点主键 ID（字符串格式），非空 */
    private String id;

    /** 所属工作空间 ID（字符串格式），非空 */
    private String workspaceId;

    /** 站点名称，非空 */
    private String name;

    /** 站点唯一标识，非空 */
    private String slug;

    /** 平台分配的免费测试子域名，非空 */
    private String testDomain;

    /** 来源模板编码快照，可为空 */
    private String templateCode;

    /** 访客站默认语言代码，如 en */
    private String defaultLanguage;

    /** 站点时区，如 Asia/Shanghai */
    private String timezone;

    /** 站点服务状态，枚举值：ACTIVE、MANUAL_SUSPENDED、EXPIRED_SUSPENDED、RECYCLED */
    private String serviceStatus;

    /** 是否处于手工停服状态 */
    private boolean manualSuspended;

    /** 是否处于超宽限期到期停服状态 */
    private boolean expiredSuspended;

    /** 是否在回收站中 */
    private boolean inRecycleBin;

    /** 站点有效期截止时间（UTC），到期后含 7 天宽限期 */
    private LocalDateTime expireTime;

    /** 移入回收站时间（UTC） */
    private LocalDateTime deletedAt;

    /** 站点发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 当前站点的页面数量，单位：页 */
    private int pageCount;

    /** 是否为本次新创建的站点；false 表示查询返回或命中幂等防重 */
    private boolean newlyCreated;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    /** 修改时间（UTC） */
    private LocalDateTime updateTime;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getTestDomain() {
        return testDomain;
    }

    public void setTestDomain(String testDomain) {
        this.testDomain = testDomain;
    }

    public String getTemplateCode() {
        return templateCode;
    }

    public void setTemplateCode(String templateCode) {
        this.templateCode = templateCode;
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public void setDefaultLanguage(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getServiceStatus() {
        return serviceStatus;
    }

    public void setServiceStatus(String serviceStatus) {
        this.serviceStatus = serviceStatus;
    }

    public boolean isManualSuspended() {
        return manualSuspended;
    }

    public void setManualSuspended(boolean manualSuspended) {
        this.manualSuspended = manualSuspended;
    }

    public boolean isExpiredSuspended() {
        return expiredSuspended;
    }

    public void setExpiredSuspended(boolean expiredSuspended) {
        this.expiredSuspended = expiredSuspended;
    }

    public boolean isInRecycleBin() {
        return inRecycleBin;
    }

    public void setInRecycleBin(boolean inRecycleBin) {
        this.inRecycleBin = inRecycleBin;
    }

    public LocalDateTime getExpireTime() {
        return expireTime;
    }

    public void setExpireTime(LocalDateTime expireTime) {
        this.expireTime = expireTime;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public int getPageCount() {
        return pageCount;
    }

    public void setPageCount(int pageCount) {
        this.pageCount = pageCount;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
