package com.concrete.platform.framework.config;

import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.entity.SysUser;
import com.concrete.platform.modules.system.repository.SysUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

/**
 * 管理员初始密码初始化器：
 * 1) 迁移脚本不保存固定口令，仅写入占位符；
 * 2) 首次启动按 APP_ADMIN_INITIAL_PASSWORD 初始化，未配置则生成随机口令并输出到启动日志；
 * 3) 初始化后按配置要求首次登录强制改密；已初始化过的账号不会被重启覆盖。
 */
@Component
public class AdminPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminPasswordInitializer.class);
    private static final String ADMIN_USERNAME = "admin";
    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789@#$%";

    private final SysUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public AdminPasswordInitializer(SysUserRepository userRepository,
                                    PasswordEncoder passwordEncoder,
                                    AppProperties appProperties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.appProperties = appProperties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long tenantId = appProperties.getTenant().getDefaultId();
        SysUser admin = userRepository.findByTenantIdAndUsername(tenantId, ADMIN_USERNAME).orElse(null);
        if (admin == null) {
            return;
        }
        String hash = admin.getPasswordHash();
        if (hash != null && !hash.isBlank() && !SystemConstants.PASSWORD_PLACEHOLDER.equals(hash)) {
            return;
        }
        String configured = appProperties.getAdmin().getInitialPassword();
        String password;
        boolean generated = false;
        if (configured != null && !configured.isBlank()) {
            if (configured.length() < 8 || configured.length() > 64) {
                throw new IllegalStateException("APP_ADMIN_INITIAL_PASSWORD 长度需为 8-64 位");
            }
            password = configured;
        } else {
            password = generateRandomPassword(16);
            generated = true;
        }
        boolean forceChange = generated || appProperties.getAdmin().isForcePasswordChange();
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setMustChangePassword(forceChange);
        admin.setFailedLoginCount(0);
        admin.setLockedUntil(null);
        userRepository.save(admin);
        if (generated) {
            log.warn("未配置 APP_ADMIN_INITIAL_PASSWORD，已为 admin 生成随机初始密码：{}（首次登录后必须修改）", password);
        } else {
            log.info("已按 APP_ADMIN_INITIAL_PASSWORD 初始化 admin 密码{}", forceChange ? "，首次登录后必须修改" : "");
        }
    }

    private String generateRandomPassword(int length) {
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(PASSWORD_CHARS.charAt(secureRandom.nextInt(PASSWORD_CHARS.length())));
        }
        return builder.toString();
    }
}
