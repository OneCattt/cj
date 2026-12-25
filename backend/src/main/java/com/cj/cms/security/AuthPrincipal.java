package com.cj.cms.security;

/**
 * 已认证主体上下文，由服务端解析令牌后写入 SecurityContext。
 * 工作空间范围严格取自服务端认证主体，不信任客户端传参（Q48）。
 * 当平台管理员进入有审计的代运营会话时，{@code userId/username/displayName} 始终保持真实平台管理员身份，
 * {@code workspaceId} 为目标企业工作空间，{@code privacyAccessAllowed} 决定是否可读取询盘等隐私数据（Q24）。
 *
 * @param userId                 实际操作人主键 ID，非空
 * @param username               实际操作人登录账号，非空
 * @param displayName            实际操作人显示名称，非空
 * @param role                   路由权限角色，枚举值：PLATFORM_ADMIN、ENTERPRISE_USER
 * @param workspaceId            目标工作空间 ID；普通平台管理员为空，企业账号或代运营会话非空
 * @param impersonationSessionId 代运营会话 ID，非代运营为空
 * @param privacyAccessAllowed   是否允许访问询盘等隐私数据（普通企业账号为 true，代运营按单次授权决定）
 * @param impersonationReason    代运营登记原因，非代运营为空
 */
public record AuthPrincipal(
        Long userId,
        String username,
        String displayName,
        String role,
        Long workspaceId,
        Long impersonationSessionId,
        boolean privacyAccessAllowed,
        String impersonationReason
) {
    /** 平台管理员角色标识 */
    public static final String ROLE_PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /** 外贸企业账号角色标识 */
    public static final String ROLE_ENTERPRISE_USER = "ENTERPRISE_USER";

    /**
     * 非代运营普通认证主体构造器（默认拥有本工作空间隐私数据访问权）。
     */
    public AuthPrincipal(
            Long userId,
            String username,
            String displayName,
            String role,
            Long workspaceId
    ) {
        this(userId, username, displayName, role, workspaceId, null, true, null);
    }

    /**
     * 当前请求是否处于平台人员代运营会话中。
     */
    public boolean isImpersonating() {
        return impersonationSessionId != null;
    }

    /**
     * 当前主体是否获准读取询盘等隐私数据（Q24）。
     */
    public boolean canAccessPrivacyData() {
        return !isImpersonating() || privacyAccessAllowed;
    }

    /**
     * 审计日志记录用的真实操作者类型：代运营仍归属 PLATFORM_ADMIN，不冒充客户账号（Q24）。
     */
    public String effectiveOperatorType() {
        return isImpersonating() ? ROLE_PLATFORM_ADMIN : role;
    }
}
