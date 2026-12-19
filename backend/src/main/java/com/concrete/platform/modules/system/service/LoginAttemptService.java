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
 * 登录失败计数与账号锁定（独立事务，避免登录失败抛出异常时回滚计数）。
 */
@Service
public class LoginAttemptService {

    private final JdbcTemplate jdbcTemplate;

    public LoginAttemptService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 记录一次登录失败，达到阈值时锁定账号。
     *
     * @return true 表示本次失败触发了账号锁定
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean registerFailure(Long userId, int maxFailures, int lockMinutes) {
        List<Integer> rows = jdbcTemplate.query(
                "SELECT failed_login_count FROM sys_user WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> rs.getInt(1), userId);
        if (rows.isEmpty()) {
            return false;
        }
        int nextCount = rows.get(0) + 1;
        if (nextCount >= Math.max(maxFailures, 1)) {
            Instant lockedUntil = Instant.now().plus(Math.max(lockMinutes, 1), ChronoUnit.MINUTES);
            jdbcTemplate.update(
                    "UPDATE sys_user SET failed_login_count = 0, locked_until = ? WHERE id = ?",
                    Timestamp.from(lockedUntil), userId);
            return true;
        }
        jdbcTemplate.update("UPDATE sys_user SET failed_login_count = ? WHERE id = ?", nextCount, userId);
        return false;
    }
}
