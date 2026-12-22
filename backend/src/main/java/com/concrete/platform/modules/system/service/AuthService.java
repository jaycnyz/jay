package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.JwtService;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.framework.security.TokenBlacklist;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.AuthDtos.ChangePasswordRequest;
import com.concrete.platform.modules.system.dto.AuthDtos.LoginRequest;
import com.concrete.platform.modules.system.dto.AuthDtos.LoginResponse;
import com.concrete.platform.modules.system.dto.AuthDtos.MeResponse;
import com.concrete.platform.modules.system.entity.SysOrg;
import com.concrete.platform.modules.system.entity.SysUser;
import com.concrete.platform.modules.system.repository.SysOrgRepository;
import com.concrete.platform.modules.system.repository.SysUserRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.time.Instant;

/**
 * 登录、登出、当前用户信息与修改密码。
 */
@Service
public class AuthService {

    private final SysUserRepository userRepository;
    private final SysOrgRepository orgRepository;
    private final UserAuthService userAuthService;
    private final PermissionService permissionService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklist tokenBlacklist;
    private final AuditLogService auditLogService;
    private final LoginAttemptService loginAttemptService;
    private final AppProperties appProperties;

    public AuthService(SysUserRepository userRepository,
                       SysOrgRepository orgRepository,
                       UserAuthService userAuthService,
                       PermissionService permissionService,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       TokenBlacklist tokenBlacklist,
                       AuditLogService auditLogService,
                       LoginAttemptService loginAttemptService,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.orgRepository = orgRepository;
        this.userAuthService = userAuthService;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklist = tokenBlacklist;
        this.auditLogService = auditLogService;
        this.loginAttemptService = loginAttemptService;
        this.appProperties = appProperties;
    }

    @Transactional
    public LoginResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        long tenantId = appProperties.getTenant().getDefaultId();
        String username = request.username().trim();
        SysUser user = userRepository.findByTenantIdAndUsername(tenantId, username).orElse(null);
        String ip = resolveClientIp(httpRequest);
        Long siteId = user == null ? null : user.getSiteId();

        if (user != null && loginAttemptService.isLocked(username, ip)) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    tenantId, user.getId(), username, "认证", "登录",
                    "登录失败次数过多，当前来源已临时锁定", "/api/auth/login", "POST", null,
                    SystemConstants.RESULT_FAIL, "登录已临时锁定", ip, null, siteId));
            throw BizException.tooManyRequests("登录失败次数过多，请稍后再试");
        }
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            boolean lockedNow = false;
            if (user != null) {
                lockedNow = loginAttemptService.registerFailure(username, ip,
                        appProperties.getSecurity().getMaxLoginFailures(),
                        appProperties.getSecurity().getLockMinutes());
            }
            String description = lockedNow ? "连续登录失败，当前来源已临时锁定" : "用户名或密码错误";
            auditLogService.record(new AuditLogService.AuditEntry(
                    tenantId, user == null ? null : user.getId(), username, "认证", "登录",
                    description, "/api/auth/login", "POST", null,
                    SystemConstants.RESULT_FAIL, description, ip, null, siteId));
            throw BizException.unauthorized("用户名或密码错误");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(user.getStatus())) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    tenantId, user.getId(), username, "认证", "登录",
                    "账号已停用", "/api/auth/login", "POST", null,
                    SystemConstants.RESULT_FAIL, "账号已停用", ip, null, siteId));
            throw BizException.forbidden("账号已停用");
        }
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        loginAttemptService.clear(username, ip);

        LoginUser loginUser = userAuthService.loadById(user.getId());
        JwtService.TokenInfo tokenInfo = jwtService.generate(loginUser);
        auditLogService.record(new AuditLogService.AuditEntry(
                tenantId, user.getId(), username, "认证", "登录",
                "登录成功", "/api/auth/login", "POST", null,
                SystemConstants.RESULT_SUCCESS, null, ip, null, loginUser.getSiteId()));
        return new LoginResponse(tokenInfo.value(), "Bearer", jwtService.getExpirationSeconds(),
                user.getId(), user.getUsername(), user.getRealName(), loginUser.isMustChangePassword());
    }

    public void logout(String token) {
        LoginUser current = SecurityUtils.currentUserOptional().orElse(null);
        if (StringUtils.hasText(token)) {
            try {
                Claims claims = jwtService.parse(token);
                tokenBlacklist.revoke(claims.getId(), claims.getExpiration().toInstant());
            } catch (Exception ignored) {
                // 令牌已失效时登出仍视为成功
            }
        }
        if (current != null) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    current.getTenantId(), current.getId(), current.getUsername(), "认证", "退出登录",
                    "退出登录", "/api/auth/logout", "POST", null,
                    SystemConstants.RESULT_SUCCESS, null, null, null, current.getSiteId()));
        }
    }

    public MeResponse me() {
        LoginUser user = SecurityUtils.currentUser();
        SysOrg org = user.getOrgId() == null ? null
                : orgRepository.findByIdAndTenantId(user.getOrgId(), user.getTenantId()).orElse(null);
        SysOrg site = user.getSiteId() == null ? null
                : orgRepository.findByIdAndTenantId(user.getSiteId(), user.getTenantId()).orElse(null);
        return new MeResponse(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getOrgId(),
                org == null ? null : org.getName(),
                user.getSiteId(),
                site == null ? null : site.getName(),
                user.getRoles(),
                user.getPermissions(),
                permissionService.menusForUser(user),
                user.isMustChangePassword()
        );
    }

    @Transactional
    public LoginResponse changePassword(ChangePasswordRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        SysUser user = userRepository.findByIdAndTenantId(current.getId(), tenantId)
                .orElseThrow(() -> BizException.unauthorized("用户不存在或已失效"));
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw BizException.badRequest("原密码不正确");
        }
        if (request.oldPassword().equals(request.newPassword())) {
            throw BizException.badRequest("新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setTokenVersion((user.getTokenVersion() == null ? 0L : user.getTokenVersion()) + 1);
        user.setUpdatedBy(user.getId());
        userRepository.save(user);

        LoginUser updated = userAuthService.loadById(user.getId());
        JwtService.TokenInfo tokenInfo = jwtService.generate(updated);
        return new LoginResponse(tokenInfo.value(), "Bearer", jwtService.getExpirationSeconds(),
                user.getId(), user.getUsername(), user.getRealName(), false);
    }

    /**
     * 解析客户端 IP：
     * - 默认使用 TCP 对端地址（不可伪造）；
     * - 仅当 trust-proxy=true 且 TCP 对端属于可信代理网段时，才采用代理传入的客户端 IP 头：
     *   优先 X-Real-IP（由 Nginx 覆盖写入），其次取 X-Forwarded-For 最右侧地址（由最近可信代理追加，左侧客户端伪造值不采信）。
     */
    private String resolveClientIp(HttpServletRequest request) {
        String remote = normalizeIp(request.getRemoteAddr());
        if (remote == null) {
            remote = request.getRemoteAddr();
        }
        if (appProperties.getSecurity().isTrustProxy() && isTrustedProxy(remote)) {
            String realIp = normalizeIp(request.getHeader("X-Real-IP"));
            if (realIp != null) {
                return realIp;
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (StringUtils.hasText(forwarded)) {
                String[] parts = forwarded.split(",");
                for (int i = parts.length - 1; i >= 0; i--) {
                    String candidate = normalizeIp(parts[i]);
                    if (candidate != null) {
                        return candidate;
                    }
                }
            }
        }
        return remote;
    }

    private String normalizeIp(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 64 || !trimmed.matches("[0-9a-fA-F:.]+")) {
            return null;
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean isTrustedProxy(String remoteIp) {
        String config = appProperties.getSecurity().getTrustedProxies();
        if (!StringUtils.hasText(config) || remoteIp == null) {
            return false;
        }
        try {
            InetAddress remote = InetAddress.getByName(remoteIp);
            for (String entry : config.split(",")) {
                String trimmed = entry.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.contains("/")) {
                    String[] parts = trimmed.split("/");
                    if (parts.length != 2) {
                        continue;
                    }
                    InetAddress network = InetAddress.getByName(parts[0]);
                    int prefix = Integer.parseInt(parts[1]);
                    if (remote.getAddress().length == network.getAddress().length
                            && prefixMatches(remote.getAddress(), network.getAddress(), prefix)) {
                        return true;
                    }
                } else {
                    InetAddress allowed = InetAddress.getByName(trimmed);
                    if (java.util.Arrays.equals(remote.getAddress(), allowed.getAddress())) {
                        return true;
                    }
                }
            }
        } catch (Exception ex) {
            return false;
        }
        return false;
    }

    private boolean prefixMatches(byte[] address, byte[] network, int prefix) {
        int maxBits = address.length * 8;
        if (prefix < 0 || prefix > maxBits) {
            return false;
        }
        int fullBytes = prefix / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (address[i] != network[i]) {
                return false;
            }
        }
        int remainingBits = prefix % 8;
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainingBits);
        return (address[fullBytes] & mask) == (network[fullBytes] & mask);
    }
}
