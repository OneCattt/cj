package com.cj.cms.dto;

/**
 * 登录响应结果。
 */
public class LoginResponse {

    /** JWT 访问令牌，非空 */
    private String accessToken;

    /** 令牌类型，固定为 Bearer */
    private String tokenType;

    /** 令牌有效时长，单位：秒 */
    private long expiresIn;

    /** 用户主键 ID（字符串格式，避免前端长整型精度丢失），非空 */
    private String userId;

    /** 登录账号，非空 */
    private String username;

    /** 显示名称，非空 */
    private String displayName;

    /** 角色标识，枚举值：PLATFORM_ADMIN、ENTERPRISE_USER */
    private String role;

    /** 所属工作空间 ID（字符串格式）；平台管理员为空，外贸企业账号非空 */
    private String workspaceId;

    /** 外贸企业名称；平台管理员为空，外贸企业账号非空 */
    private String enterpriseName;

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(String workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }
}
