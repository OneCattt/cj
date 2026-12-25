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
 * 签名密钥来自持久化配置，服务重启后已签发且未过期的令牌仍可校验通过。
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
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(expirationSeconds);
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
            return Optional.of(new AuthPrincipal(userId, username, displayName, role, workspaceId));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }
}
