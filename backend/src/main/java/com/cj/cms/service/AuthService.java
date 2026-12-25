package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.LoginRequest;
import com.cj.cms.dto.LoginResponse;
import com.cj.cms.entity.EnterpriseAccount;
import com.cj.cms.entity.PlatformAdmin;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.EnterpriseAccountMapper;
import com.cj.cms.mapper.PlatformAdminMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.security.JwtTokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * 平台管理员与外贸企业账号认证服务。
 */
@Service
public class AuthService {

    private final PlatformAdminMapper platformAdminMapper;
    private final EnterpriseAccountMapper enterpriseAccountMapper;
    private final WorkspaceMapper workspaceMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            PlatformAdminMapper platformAdminMapper,
            EnterpriseAccountMapper enterpriseAccountMapper,
            WorkspaceMapper workspaceMapper,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService
    ) {
        this.platformAdminMapper = platformAdminMapper;
        this.enterpriseAccountMapper = enterpriseAccountMapper;
        this.workspaceMapper = workspaceMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    /**
     * 平台管理员登录。
     */
    public LoginResponse loginPlatformAdmin(LoginRequest request) {
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);
        PlatformAdmin admin = platformAdminMapper.selectOne(
                new LambdaQueryWrapper<PlatformAdmin>()
                        .eq(PlatformAdmin::getUsername, username)
                        .last("LIMIT 1")
        );
        if (admin == null || !passwordEncoder.matches(request.getPassword(), admin.getPasswordHash())) {
            throw BusinessException.unauthorized("账号或密码错误");
        }
        if (!"ACTIVE".equals(admin.getStatus())) {
            throw BusinessException.forbidden("该平台管理员账号已停用");
        }
        AuthPrincipal principal = new AuthPrincipal(
                admin.getId(),
                admin.getUsername(),
                admin.getDisplayName(),
                AuthPrincipal.ROLE_PLATFORM_ADMIN,
                null
        );
        return buildLoginResponse(principal, null);
    }

    /**
     * 外贸企业账号登录客户工作台。
     */
    public LoginResponse loginEnterprise(LoginRequest request) {
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);
        EnterpriseAccount account = enterpriseAccountMapper.selectOne(
                new LambdaQueryWrapper<EnterpriseAccount>()
                        .eq(EnterpriseAccount::getUsername, username)
                        .last("LIMIT 1")
        );
        if (account == null || !passwordEncoder.matches(request.getPassword(), account.getPasswordHash())) {
            throw BusinessException.unauthorized("账号或密码错误");
        }
        if (!"ACTIVE".equals(account.getStatus())) {
            throw BusinessException.forbidden("该外贸企业账号已停用，请联系平台管理员");
        }
        Workspace workspace = workspaceMapper.selectById(account.getWorkspaceId());
        if (workspace == null) {
            throw BusinessException.forbidden("所属工作空间不存在，请联系平台管理员");
        }
        AuthPrincipal principal = new AuthPrincipal(
                account.getId(),
                account.getUsername(),
                account.getDisplayName(),
                AuthPrincipal.ROLE_ENTERPRISE_USER,
                workspace.getId()
        );
        return buildLoginResponse(principal, workspace.getEnterpriseName());
    }

    private LoginResponse buildLoginResponse(AuthPrincipal principal, String enterpriseName) {
        LoginResponse response = new LoginResponse();
        response.setAccessToken(jwtTokenService.generateToken(principal));
        response.setTokenType("Bearer");
        response.setExpiresIn(jwtTokenService.getExpirationSeconds());
        response.setUserId(String.valueOf(principal.userId()));
        response.setUsername(principal.username());
        response.setDisplayName(principal.displayName());
        response.setRole(principal.role());
        response.setWorkspaceId(principal.workspaceId() == null ? null : String.valueOf(principal.workspaceId()));
        response.setEnterpriseName(enterpriseName);
        return response;
    }
}
