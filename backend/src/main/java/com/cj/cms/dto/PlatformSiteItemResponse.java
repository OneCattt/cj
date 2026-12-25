package com.cj.cms.dto;

import java.time.LocalDateTime;

/**
 * 平台管理后台查看站点归属与状态的视图对象（Issue #8 · Q22）。
 */
public class PlatformSiteItemResponse {

    /** 站点主键 ID */
    private String siteId;

    /** 所属工作空间 ID */
    private String workspaceId;

    /** 所属工作空间编码 */
    private String workspaceCode;

    /** 所属外贸企业名称 */
    private String enterpriseName;

    /** 站点名称 */
    private String siteName;

    /** 站点唯一标识 */
    private String slug;

    /** 平台分配测试子域名 */
    private String testDomain;

    /** 服务状态：ACTIVE、MANUAL_SUSPENDED、EXPIRED_SUSPENDED、RECYCLED */
    private String serviceStatus;

    /** 是否处于手工停服状态 */
    private boolean manualSuspended;

    /** 是否处于到期停服状态 */
    private boolean expiredSuspended;

    /** 是否位于回收站中 */
    private boolean inRecycleBin;

    /** 站点到期时间（UTC） */
    private LocalDateTime expireTime;

    /** 移入回收站时间（UTC） */
    private LocalDateTime deletedAt;

    /** 发布状态：DRAFT、PUBLISHED */
    private String publishStatus;

    /** 站点默认语言 */
    private String defaultLanguage;

    /** 创建时间（UTC） */
    private LocalDateTime createTime;

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getWorkspaceCode() {
        return workspaceCode;
    }

    public void setWorkspaceCode(String workspaceCode) {
        this.workspaceCode = workspaceCode;
    }

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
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

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public void setDefaultLanguage(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
