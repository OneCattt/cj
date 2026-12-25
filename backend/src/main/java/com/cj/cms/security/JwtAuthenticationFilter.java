package com.cj.cms.security;

import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.PlatformAdmin;
import com.cj.cms.mapper.EnterpriseAccountMapper;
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
import java.util.List;

/**
 * Bearer JWT 认证过滤器。
 * 解析令牌并核验账号实时状态，确保停用或删除后的账号立即失去访问权限。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final PlatformAdminMapper platformAdminMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            PlatformAdminMapper platformAdminMapper,
            EnterpriseAccountMapper enterpriseAccountMapper
    ) {
        this.jwtTokenService = jwtTokenService;
        this.platformAdminMapper = platformAdminMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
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
