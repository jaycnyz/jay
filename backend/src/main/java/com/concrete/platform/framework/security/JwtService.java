package com.concrete.platform.framework.security;

import com.concrete.platform.framework.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtService {

    public static final String CLAIM_TOKEN_VERSION = "ver";

    private final SecretKey key;
    private final long expirationMinutes;
    private final String issuer;

    public JwtService(AppProperties properties) {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("必须通过环境变量 APP_JWT_SECRET 配置 JWT 签名密钥（不少于 32 字节）");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("APP_JWT_SECRET 长度必须不少于 32 字节");
        }
        if (secret.contains("change-me") || secret.contains("dev-jwt-secret")) {
            throw new IllegalStateException("APP_JWT_SECRET 不能使用示例/默认占位密钥，请生成随机强密钥");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = properties.getJwt().getExpirationMinutes();
        this.issuer = properties.getJwt().getIssuer();
    }

    public TokenInfo generate(LoginUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(expirationMinutes, ChronoUnit.MINUTES);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim(CLAIM_TOKEN_VERSION, user.getTokenVersion())
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new TokenInfo(token, jti, expiresAt);
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getExpirationSeconds() {
        return expirationMinutes * 60;
    }

    public record TokenInfo(String value, String jti, Instant expiresAt) {
    }
}
