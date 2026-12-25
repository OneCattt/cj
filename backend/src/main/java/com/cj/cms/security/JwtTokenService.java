package com.cj.cms.security;

import com.cj.cms.config.CjProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * JWT 令牌签发与校验服务。
 * 支持平台管理员令牌、外贸企业令牌与短有效期代运营会话令牌（Q24）。
 */
@Service
public class JwtTokenService {

    private final SecretKey secretKey;
    private final long expirationSeconds;

    public JwtTokenService(CjProperties properties) {
        byte[] keyBytes = properties.getSecurity().getJwtSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("cj.security.jwt-secret 长度不得少于 32 字节");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationSeconds = properties.getSecurity().getJwtExpirationSeconds();
    }

    /**
     * 为指定认证主体签发 JWT 访问令牌。
     */
    public String generateToken(AuthPrincipal principal) {
        return generateTokenWithTtl(principal, expirationSeconds);
    }

    /**
     * 为指定认证主体签发指定有效期的 JWT 访问令牌（用于代运营短时会话）。
     */
    public String generateTokenWithTtl(AuthPrincipal principal, long ttlSeconds) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(ttlSeconds);
        var builder = Jwts.builder()
                .subject(String.valueOf(principal.userId()))
                .claim("username", principal.username())
                .claim("displayName", principal.displayName())
                .claim("role", principal.role())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry));
        if (principal.workspaceId() != null) {
            builder.claim("workspaceId", principal.workspaceId());
        }
        if (principal.impersonationSessionId() != null) {
            builder.claim("impersonationSessionId", principal.impersonationSessionId());
            builder.claim("privacyAccessAllowed", principal.privacyAccessAllowed());
        }
        return builder.signWith(secretKey).compact();
    }

    /**
     * 解析并校验 JWT 访问令牌，无效或过期时返回空。
     */
    public Optional<AuthPrincipal> parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Long userId = Long.parseLong(claims.getSubject());
            String username = claims.get("username", String.class);
            String displayName = claims.get("displayName", String.class);
            String role = claims.get("role", String.class);
            Number wsNum = claims.get("workspaceId", Number.class);
            Long workspaceId = wsNum == null ? null : wsNum.longValue();
            Number impNum = claims.get("impersonationSessionId", Number.class);
            Long impSessionId = impNum == null ? null : impNum.longValue();
            Boolean privacyAllowed = claims.get("privacyAccessAllowed", Boolean.class);
            boolean allowPrivacy = impSessionId == null || Boolean.TRUE.equals(privacyAllowed);
            return Optional.of(new AuthPrincipal(
                    userId, username, displayName, role, workspaceId, impSessionId, allowPrivacy, null
            ));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }
}
