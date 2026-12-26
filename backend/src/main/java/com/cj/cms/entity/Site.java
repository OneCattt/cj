package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 外贸企业独立站点持久化实体，对应表 {@code site}。
 * 严格归属于指定工作空间（Q48），并通过行锁校验工作空间最大站点数上限（Q25、Q53）。
 */
@TableName("site")
public class Site {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属工作空间 ID，非空 */
    private Long workspaceId;

    /** 站点名称，非空 */
    private String name;

    /** 站点唯一标识（用于测试子域前缀），全平台逻辑未删除范围内唯一，非空 */
    private String slug;

    /** 平台分配的免费测试子域名，全平台逻辑未删除范围内唯一，非空 */
    private String testDomain;

    /** 创建时使用的建站模板 ID，可为空；仅记录来源，不随模板修改联动 */
    private Long templateId;

    /** 创建时使用的模板编码快照，可为空 */
    private String templateCode;

    /** 访客站默认语言代码，默认 en（英文，Q59） */
    private String defaultLanguage;

    /** 站点时区，默认 Asia/Shanghai（北京时间，Q59） */
    private String timezone;

    /** 站点独立主题配置副本 JSON，非空 */
    private String themeConfigJson;

    /** 站点品牌与联系方式草稿 JSON，可为空 */
    private String brandDraftJson;

    /** 站点品牌与联系方式已发布快照 JSON，可为空 */
    private String brandPublishedJson;

    /** 站点 SEO 标题后缀（Issue #64） */
    private String seoTitleSuffix;

    /** 站点默认 SEO 描述（Issue #64） */
    private String seoDefaultDescription;

    /** 社交入口链接 JSON（WhatsApp、LinkedIn 等，Issue #64） */
    private String socialLinksJson;

    /** 按站点配置的 Google Tag ID（Issue #65） */
    private String googleTagId;

    /** 是否启用 Google Tag：0 停用，1 启用（Issue #65） */
    private Integer googleTagEnabled;

    /** 站点服务状态派生值：ACTIVE、MANUAL_SUSPENDED、EXPIRED_SUSPENDED、RECYCLED */
    private String serviceStatus;

    /** 手工停服独立标记，0：否，1：是（ADR-0004） */
    private Integer manualSuspended;

    /** 超宽限期到期停服独立标记，0：否，1：是（ADR-0004） */
    private Integer expiredSuspended;

    /** 站点有效期截止时间（UTC），到期后含 7 天宽限期 */
    private LocalDateTime expireTime;

    /** 回收站软删标记，0：正常，1：已移入回收站（ADR-0004、Q28） */
    private Integer inRecycleBin;

    /** 移入回收站时间（UTC），未删除时为空 */
    private LocalDateTime deletedAt;

    /** 站点发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 建站幂等请求键，可为空；非空时在工作空间内逻辑未删除范围唯一 */
    private String createRequestKey;

    /** 站点已发布内容缓存版本号，每次发布/回退/停服/域名变更原子递增（Issue #79） */
    private Long cacheEpoch;

    /** 是否启用访客站静态缓存，0：按站降级动态渲染，1：启用（Issue #79） */
    private Integer staticCacheEnabled;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 创建时间（UTC），毫秒精度 */
    private LocalDateTime createTime;

    /** 修改时间（UTC），毫秒精度 */
    private LocalDateTime updateTime;

    /** 逻辑删除标记，0：未删除，1：已删除 */
    @TableLogic
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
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

    public Long getTemplateId() {
        return templateId;
    }

    public void setTemplateId(Long templateId) {
        this.templateId = templateId;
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

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public String getBrandDraftJson() {
        return brandDraftJson;
    }

    public void setBrandDraftJson(String brandDraftJson) {
        this.brandDraftJson = brandDraftJson;
    }

    public String getBrandPublishedJson() {
        return brandPublishedJson;
    }

    public void setBrandPublishedJson(String brandPublishedJson) {
        this.brandPublishedJson = brandPublishedJson;
    }

    public String getSeoTitleSuffix() { return seoTitleSuffix; }
    public void setSeoTitleSuffix(String seoTitleSuffix) { this.seoTitleSuffix = seoTitleSuffix; }
    public String getSeoDefaultDescription() { return seoDefaultDescription; }
    public void setSeoDefaultDescription(String seoDefaultDescription) { this.seoDefaultDescription = seoDefaultDescription; }
    public String getSocialLinksJson() { return socialLinksJson; }
    public void setSocialLinksJson(String socialLinksJson) { this.socialLinksJson = socialLinksJson; }
    public String getGoogleTagId() { return googleTagId; }
    public void setGoogleTagId(String googleTagId) { this.googleTagId = googleTagId; }
    public Integer getGoogleTagEnabled() { return googleTagEnabled; }
    public void setGoogleTagEnabled(Integer googleTagEnabled) { this.googleTagEnabled = googleTagEnabled; }

    public String getServiceStatus() {
        return serviceStatus;
    }

    public void setServiceStatus(String serviceStatus) {
        this.serviceStatus = serviceStatus;
    }

    public Integer getManualSuspended() {
        return manualSuspended;
    }

    public void setManualSuspended(Integer manualSuspended) {
        this.manualSuspended = manualSuspended;
    }

    public Integer getExpiredSuspended() {
        return expiredSuspended;
    }

    public void setExpiredSuspended(Integer expiredSuspended) {
        this.expiredSuspended = expiredSuspended;
    }

    public LocalDateTime getExpireTime() {
        return expireTime;
    }

    public void setExpireTime(LocalDateTime expireTime) {
        this.expireTime = expireTime;
    }

    public Integer getInRecycleBin() {
        return inRecycleBin;
    }

    public void setInRecycleBin(Integer inRecycleBin) {
        this.inRecycleBin = inRecycleBin;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }

    /**
     * 按 ADR-0004 独立限制叠加规则重算派生服务状态（优先级：回收站 > 手工停服 > 到期停服 > 正常）。
     */
    public void recomputeServiceStatus() {
        if (inRecycleBin != null && inRecycleBin == 1) {
            this.serviceStatus = "RECYCLED";
        } else if (manualSuspended != null && manualSuspended == 1) {
            this.serviceStatus = "MANUAL_SUSPENDED";
        } else if (expiredSuspended != null && expiredSuspended == 1) {
            this.serviceStatus = "EXPIRED_SUSPENDED";
        } else {
            this.serviceStatus = "ACTIVE";
        }
    }

    /**
     * 判断站点在指定 UTC 时刻是否允许对外提供公开访问与询盘服务（含 7 天宽限期规则，Q28、Q29、ADR-0004）。
     */
    public boolean isPubliclyAvailableAt(LocalDateTime nowUtc) {
        if (inRecycleBin != null && inRecycleBin == 1) {
            return false;
        }
        if (manualSuspended != null && manualSuspended == 1) {
            return false;
        }
        if (expiredSuspended != null && expiredSuspended == 1) {
            return false;
        }
        if (!"ACTIVE".equals(serviceStatus)) {
            return false;
        }
        return expireTime == null || !nowUtc.isAfter(expireTime.plusDays(7));
    }

    public String getPublishStatus() {
        return publishStatus;
    }

    public void setPublishStatus(String publishStatus) {
        this.publishStatus = publishStatus;
    }

    public String getCreateRequestKey() {
        return createRequestKey;
    }

    public void setCreateRequestKey(String createRequestKey) {
        this.createRequestKey = createRequestKey;
    }

    public Long getUpdateUserId() {
        return updateUserId;
    }

    public void setUpdateUserId(Long updateUserId) {
        this.updateUserId = updateUserId;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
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

    public Integer getIsDeleted() {
        return isDeleted;
    }

    public void setIsDeleted(Integer isDeleted) {
        this.isDeleted = isDeleted;
    }

    public Long getCacheEpoch() {
        return cacheEpoch;
    }

    public void setCacheEpoch(Long cacheEpoch) {
        this.cacheEpoch = cacheEpoch;
    }

    public Integer getStaticCacheEnabled() {
        return staticCacheEnabled;
    }

    public void setStaticCacheEnabled(Integer staticCacheEnabled) {
        this.staticCacheEnabled = staticCacheEnabled;
    }
}
