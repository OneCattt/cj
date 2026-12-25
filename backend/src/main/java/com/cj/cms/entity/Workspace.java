package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 外贸企业独立工作空间持久化实体，对应表 {@code workspace}。
 * 每家外贸企业拥有独立工作空间，管理名下站点、共享存储和 AI 积分额度。
 */
@TableName("workspace")
public class Workspace {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 外贸企业名称，非空 */
    private String enterpriseName;

    /** 工作空间唯一编码，非空 */
    private String code;

    /** 最大站点数，单位：个，默认 1 */
    private Integer maxSites;

    /** 共享存储上限，单位：字节，默认 5 GB（5368709120） */
    private Long maxStorageBytes;

    /** 已使用共享存储，单位：字节，默认 0 */
    private Long usedStorageBytes;

    /** 单站最大域名数，单位：个，默认 3 */
    private Integer maxDomainsPerSite;

    /** 单站可启用语言数（含默认语言），单位：种，默认 5 */
    private Integer maxLanguagesPerSite;

    /** 可用 AI 积分余额，单位：积分，新企业首次开户发放 1,000 */
    private Long aiCreditBalance;

    /** 预占中的 AI 积分，单位：积分，默认 0 */
    private Long aiCreditReserved;

    /** 工作空间状态，枚举值：ACTIVE（正常）、DISABLED（停用），非空 */
    private String status;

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

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Integer getMaxSites() {
        return maxSites;
    }

    public void setMaxSites(Integer maxSites) {
        this.maxSites = maxSites;
    }

    public Long getMaxStorageBytes() {
        return maxStorageBytes;
    }

    public void setMaxStorageBytes(Long maxStorageBytes) {
        this.maxStorageBytes = maxStorageBytes;
    }

    public Long getUsedStorageBytes() {
        return usedStorageBytes;
    }

    public void setUsedStorageBytes(Long usedStorageBytes) {
        this.usedStorageBytes = usedStorageBytes;
    }

    public Integer getMaxDomainsPerSite() {
        return maxDomainsPerSite;
    }

    public void setMaxDomainsPerSite(Integer maxDomainsPerSite) {
        this.maxDomainsPerSite = maxDomainsPerSite;
    }

    public Integer getMaxLanguagesPerSite() {
        return maxLanguagesPerSite;
    }

    public void setMaxLanguagesPerSite(Integer maxLanguagesPerSite) {
        this.maxLanguagesPerSite = maxLanguagesPerSite;
    }

    public Long getAiCreditBalance() {
        return aiCreditBalance;
    }

    public void setAiCreditBalance(Long aiCreditBalance) {
        this.aiCreditBalance = aiCreditBalance;
    }

    public Long getAiCreditReserved() {
        return aiCreditReserved;
    }

    public void setAiCreditReserved(Long aiCreditReserved) {
        this.aiCreditReserved = aiCreditReserved;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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
