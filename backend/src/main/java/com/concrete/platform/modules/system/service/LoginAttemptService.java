package com.concrete.platform.modules.system.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 登录失败计数与锁定（按「用户名 + 来源 IP」维度记录）。
 * 按 IP 隔离可避免攻击者通过错误密码从其他来源锁定他人账号（账号级 DoS）；
 * 独立事务写入，避免登录失败抛出异常时回滚计数。
 */
@Service
public class LoginAttemptService {

    private final JdbcTemplate jdbcTemplate;

    public LoginAttemptService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isLocked(String username, String clientIp) {
        List<Instant> rows = jdbcTemplate.query(
                "SELECT locked_until FROM sys_login_attempt WHERE username = ? AND client_ip = ?",
                (rs, rowNum) -> {
                    Timestamp lockedUntil = rs.getTimestamp(1);
                    return lockedUntil == null ? null : lockedUntil.toInstant();
                }, username, clientIp);
        return !rows.isEmpty() && rows.get(0) != null && rows.get(0).isAfter(Instant.now());
    }

    /**
     * 记录一次登录失败，达到阈值时锁定该「用户名 + 来源 IP」组合。
     *
     * @return true 表示本次失败触发了锁定
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean registerFailure(String username, String clientIp, int maxFailures, int lockMinutes) {
        jdbcTemplate.update(
                "INSERT INTO sys_login_attempt (username, client_ip) VALUES (?, ?) "
                        + "ON CONFLICT (username, client_ip) DO NOTHING",
                username, clientIp);
        List<Integer> rows = jdbcTemplate.query(
                "SELECT failed_count FROM sys_login_attempt WHERE username = ? AND client_ip = ? FOR UPDATE",
                (rs, rowNum) -> rs.getInt(1), username, clientIp);
        if (rows.isEmpty()) {
            return false;
        }
        int nextCount = rows.get(0) + 1;
        if (nextCount >= Math.max(maxFailures, 1)) {
            Instant lockedUntil = Instant.now().plus(Math.max(lockMinutes, 1), ChronoUnit.MINUTES);
            jdbcTemplate.update(
                    "UPDATE sys_login_attempt SET failed_count = 0, locked_until = ?, updated_at = now() "
                            + "WHERE username = ? AND client_ip = ?",
                    Timestamp.from(lockedUntil), username, clientIp);
            return true;
        }
        jdbcTemplate.update(
                "UPDATE sys_login_attempt SET failed_count = ?, updated_at = now() "
                        + "WHERE username = ? AND client_ip = ?",
                nextCount, username, clientIp);
        return false;
    }

    public void clear(String username, String clientIp) {
        jdbcTemplate.update(
                "DELETE FROM sys_login_attempt WHERE username = ? AND client_ip = ?", username, clientIp);
    }
}
