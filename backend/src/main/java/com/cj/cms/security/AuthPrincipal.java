package com.cj.cms.security;

/**
 * 已认证主体上下文，由服务端解析令牌后写入 SecurityContext。
 * 工作空间范围严格取自服务端认证主体，不信任客户端传参（Q48）。
 *
 * @param userId      用户主键 ID，非空
 * @param username    登录账号，非空
 * @param displayName 显示名称，非空
 * @param role        角色标识，枚举值：PLATFORM_ADMIN、ENTERPRISE_USER
 * @param workspaceId 所属工作空间 ID；平台管理员为空，外贸企业账号非空
 */
public record AuthPrincipal(
        Long userId,
        String username,
        String displayName,
        String role,
        Long workspaceId
) {
    /** 平台管理员角色标识 */
    public static final String ROLE_PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /** 外贸企业账号角色标识 */
    public static final String ROLE_ENTERPRISE_USER = "ENTERPRISE_USER";
}
