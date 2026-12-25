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

    /** 站点服务状态，枚举值：ACTIVE（正常）、MANUAL_SUSPENDED（手工停服）、EXPIRED_SUSPENDED（到期停服） */
    private String serviceStatus;

    /** 站点发布状态，枚举值：DRAFT（未发布）、PUBLISHED（已发布） */
    private String publishStatus;

    /** 建站幂等请求键，可为空；非空时在工作空间内逻辑未删除范围唯一 */
    private String createRequestKey;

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

    public String getServiceStatus() {
        return serviceStatus;
    }

    public void setServiceStatus(String serviceStatus) {
        this.serviceStatus = serviceStatus;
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
}
