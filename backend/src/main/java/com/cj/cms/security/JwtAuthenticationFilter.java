package com.cj.cms.security;

import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.ImpersonationSession;
import com.cj.cms.entity.PlatformAdmin;
import com.cj.cms.mapper.EnterpriseAccountMapper;
import com.cj.cms.mapper.ImpersonationSessionMapper;
import com.cj.cms.mapper.PlatformAdminMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Bearer JWT 认证过滤器。
 * 1. 对普通账号核验数据库实时状态，账号停用立即失效（Q23）；
 * 2. 对代运营令牌核验数据库中的代运营会话实时状态、目标工作空间与独立隐私授权，
 *    切换企业或结束会话后旧令牌立即作废且绝不沿用隐私权限（Q24）。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final PlatformAdminMapper platformAdminMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;
    private final ImpersonationSessionMapper impersonationSessionMapper;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            PlatformAdminMapper platformAdminMapper,
            EnterpriseAccountMapper enterpriseAccountMapper,
            ImpersonationSessionMapper impersonationSessionMapper
    ) {
        this.jwtTokenService = jwtTokenService;
        this.platformAdminMapper = platformAdminMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
        this.impersonationSessionMapper = impersonationSessionMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            jwtTokenService.parseToken(token).ifPresent(this::authenticateIfActive);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticateIfActive(AuthPrincipal tokenPrincipal) {
        // 代运营会话令牌：核验管理员实时活跃 + 代运营会话 ACTIVE 且未过期，权限与目标空间以数据库为准
        if (tokenPrincipal.isImpersonating()) {
            ImpersonationSession session = impersonationSessionMapper.selectById(tokenPrincipal.impersonationSessionId());
            if (session == null || !"ACTIVE".equals(session.getStatus())) {
                return;
            }
            if (session.getExpiresAt() != null && session.getExpiresAt().isBefore(LocalDateTime.now(ZoneOffset.UTC))) {
                return;
            }
            if (!session.getAdminId().equals(tokenPrincipal.userId())) {
                return;
            }
            PlatformAdmin admin = platformAdminMapper.selectById(session.getAdminId());
            if (admin == null || !"ACTIVE".equals(admin.getStatus())) {
                return;
            }
            boolean privacyAllowed = session.getAllowPrivacyAccess() != null && session.getAllowPrivacyAccess() == 1;
            AuthPrincipal verified = new AuthPrincipal(
                    admin.getId(),
                    admin.getUsername(),
                    admin.getDisplayName(),
                    AuthPrincipal.ROLE_ENTERPRISE_USER,
                    session.getTargetWorkspaceId(),
                    session.getId(),
                    privacyAllowed,
                    session.getReason()
            );
            setAuthentication(verified);
            return;
        }

        if (AuthPrincipal.ROLE_PLATFORM_ADMIN.equals(tokenPrincipal.role())) {
            PlatformAdmin admin = platformAdminMapper.selectById(tokenPrincipal.userId());
            if (admin == null || !"ACTIVE".equals(admin.getStatus())) {
                return;
            }
            AuthPrincipal verified = new AuthPrincipal(
                    admin.getId(),
                    admin.getUsername(),
                    admin.getDisplayName(),
                    AuthPrincipal.ROLE_PLATFORM_ADMIN,
                    null
            );
            setAuthentication(verified);
        } else if (AuthPrincipal.ROLE_ENTERPRISE_USER.equals(tokenPrincipal.role())) {
            EnterpriseAccount account = enterpriseAccountMapper.selectById(tokenPrincipal.userId());
            if (account == null || !"ACTIVE".equals(account.getStatus())) {
                return;
            }
            AuthPrincipal verified = new AuthPrincipal(
                    account.getId(),
                    account.getUsername(),
                    account.getDisplayName(),
                    AuthPrincipal.ROLE_ENTERPRISE_USER,
                    account.getWorkspaceId()
            );
            setAuthentication(verified);
        }
    }

    private void setAuthentication(AuthPrincipal principal) {
        var authority = new SimpleGrantedAuthority("ROLE_" + principal.role());
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of(authority));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
