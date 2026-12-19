package com.concrete.platform.framework.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 登出令牌黑名单（数据库持久化，支持重启与多实例共享）。
 */
@Component
public class TokenBlacklist {

    private final JdbcTemplate jdbcTemplate;

    public TokenBlacklist(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || expiresAt == null) {
            return;
        }
        // 顺带清理已过期记录，避免表无限增长
        jdbcTemplate.update("DELETE FROM sys_revoked_token WHERE expires_at < now()");
        jdbcTemplate.update(
                "INSERT INTO sys_revoked_token (jti, expires_at) VALUES (?, ?) ON CONFLICT (jti) DO NOTHING",
                jti, Timestamp.from(expiresAt));
    }

    public boolean isRevoked(String jti) {
        if (jti == null) {
            return false;
        }
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM sys_revoked_token WHERE jti = ? AND expires_at > now())",
                Boolean.class, jti);
        return Boolean.TRUE.equals(exists);
    }
}
