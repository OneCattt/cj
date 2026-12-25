package com.cj.cms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 系统操作与代运营审计日志实体，对应表 {@code system_audit_log}（Issues #8、#9、#10 · Q22、Q23、Q24）。
 * 代运营期间记录真实平台管理员身份与会话 ID，绝不冒充客户账号。
 */
@TableName("system_audit_log")
public class SystemAuditLog {

    /** 主键 ID（雪花算法生成），非空 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 实际操作者类型，枚举值：PLATFORM_ADMIN、ENTERPRISE_USER、SYSTEM */
    private String operatorType;

    /** 实际操作者 ID */
    private Long operatorId;

    /** 实际操作者登录账号 */
    private String operatorUsername;

    /** 实际操作者显示名称 */
    private String operatorDisplayName;

    /** 代运营会话 ID，非代运营操作为空 */
    private Long impersonationSessionId;

    /** 操作动作编码，如 ACCOUNT_DISABLE、WORKSPACE_QUOTA_UPDATE、IMPERSONATION_START */
    private String action;

    /** 目标工作空间 ID，可空 */
    private Long targetWorkspaceId;

    /** 目标站点 ID，可空 */
    private Long targetSiteId;

    /** 目标资源类型，如 ENTERPRISE_ACCOUNT、WORKSPACE、SITE_PAGE、SITE_PRODUCT */
    private String targetType;

    /** 目标资源 ID（字符串格式） */
    private String targetId;

    /** 操作原因或代运营原因 */
    private String reason;

    /** 结构化操作详情 JSON */
    private String detailJson;

    /** 修改用户 ID，默认 0 */
    private Long updateUserId;

    /** 新增用户 ID，默认 0 */
    private Long createUserId;

    /** 操作时间（UTC），毫秒精度 */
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

    public String getOperatorType() {
        return operatorType;
    }

    public void setOperatorType(String operatorType) {
        this.operatorType = operatorType;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public String getOperatorUsername() {
        return operatorUsername;
    }

    public void setOperatorUsername(String operatorUsername) {
        this.operatorUsername = operatorUsername;
    }

    public String getOperatorDisplayName() {
        return operatorDisplayName;
    }

    public void setOperatorDisplayName(String operatorDisplayName) {
        this.operatorDisplayName = operatorDisplayName;
    }

    public Long getImpersonationSessionId() {
        return impersonationSessionId;
    }

    public void setImpersonationSessionId(Long impersonationSessionId) {
        this.impersonationSessionId = impersonationSessionId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public Long getTargetWorkspaceId() {
        return targetWorkspaceId;
    }

    public void setTargetWorkspaceId(Long targetWorkspaceId) {
        this.targetWorkspaceId = targetWorkspaceId;
    }

    public Long getTargetSiteId() {
        return targetSiteId;
    }

    public void setTargetSiteId(Long targetSiteId) {
        this.targetSiteId = targetSiteId;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getDetailJson() {
        return detailJson;
    }

    public void setDetailJson(String detailJson) {
        this.detailJson = detailJson;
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
