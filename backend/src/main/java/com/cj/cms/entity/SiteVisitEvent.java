package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站点逐页访问与流量来源归因事件实体，对应表 {@code site_visit_event}（Issues #66–#68）。
 * 所有时间点统一以 UTC {@code occurredAt} 落盘，查询和导出按站点时区实时换算，保持绝对时间点不变。
 */
@TableName("site_visit_event")
public class SiteVisitEvent {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 所属工作空间 ID */
    private Long workspaceId;
    /** 所属站点 ID */
    private Long siteId;
    /** 匿名访客标识（用于跨日 UV 去重） */
    private String visitorId;
    /** 会话标识（用于站内跳转保留首跳来源） */
    private String sessionId;
    /** 访问页面路径 */
    private String pagePath;
    /** 地区代码 */
    private String countryRegion;
    /** 设备类型：DESKTOP、TABLET、MOBILE */
    private String deviceType;
    /** 归因来源域名 */
    private String referrerHost;
    /** 来源类型：DIRECT、SEARCH、SOCIAL、AI_REFERRAL、REFERRAL、CRAWLER */
    private String trafficSource;
    /** 是否爬虫：0 真实访客，1 爬虫 */
    private Integer isBot;
    /** 访客 User-Agent */
    private String userAgent;
    /** 访问发生精确时间点（UTC） */
    private LocalDateTime occurredAt;
    private Long updateUserId;
    private Long createUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(Long workspaceId) { this.workspaceId = workspaceId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getVisitorId() { return visitorId; }
    public void setVisitorId(String visitorId) { this.visitorId = visitorId; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public String getPagePath() { return pagePath; }
    public void setPagePath(String pagePath) { this.pagePath = pagePath; }
    public String getCountryRegion() { return countryRegion; }
    public void setCountryRegion(String countryRegion) { this.countryRegion = countryRegion; }
    public String getDeviceType() { return deviceType; }
    public void setDeviceType(String deviceType) { this.deviceType = deviceType; }
    public String getReferrerHost() { return referrerHost; }
    public void setReferrerHost(String referrerHost) { this.referrerHost = referrerHost; }
    public String getTrafficSource() { return trafficSource; }
    public void setTrafficSource(String trafficSource) { this.trafficSource = trafficSource; }
    public Integer getIsBot() { return isBot; }
    public void setIsBot(Integer isBot) { this.isBot = isBot; }
    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
    public Long getUpdateUserId() { return updateUserId; }
    public void setUpdateUserId(Long updateUserId) { this.updateUserId = updateUserId; }
    public Long getCreateUserId() { return createUserId; }
    public void setCreateUserId(Long createUserId) { this.createUserId = createUserId; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
    public Integer getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Integer isDeleted) { this.isDeleted = isDeleted; }
}
