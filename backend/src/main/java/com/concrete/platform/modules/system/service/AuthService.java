package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.JwtService;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.framework.security.TokenBlacklist;
import com.concrete.platform.modules.system.SystemConstants;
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

/**
 * 登录、登出与当前用户信息。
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
    private final AppProperties appProperties;

    public AuthService(SysUserRepository userRepository,
                       SysOrgRepository orgRepository,
                       UserAuthService userAuthService,
                       PermissionService permissionService,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       TokenBlacklist tokenBlacklist,
                       AuditLogService auditLogService,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.orgRepository = orgRepository;
        this.userAuthService = userAuthService;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklist = tokenBlacklist;
        this.auditLogService = auditLogService;
        this.appProperties = appProperties;
    }

    @Transactional
    public LoginResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        long tenantId = appProperties.getTenant().getDefaultId();
        String username = request.username().trim();
        SysUser user = userRepository.findByTenantIdAndUsername(tenantId, username).orElse(null);
        String ip = clientIp(httpRequest);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    tenantId, user == null ? null : user.getId(), username, "认证", "登录",
                    "用户名或密码错误", "/api/auth/login", "POST", null,
                    SystemConstants.RESULT_FAIL, "用户名或密码错误", ip, null));
            throw BizException.unauthorized("用户名或密码错误");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(user.getStatus())) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    tenantId, user.getId(), username, "认证", "登录",
                    "账号已停用", "/api/auth/login", "POST", null,
                    SystemConstants.RESULT_FAIL, "账号已停用", ip, null));
            throw BizException.forbidden("账号已停用");
        }
        LoginUser loginUser = userAuthService.loadById(user.getId());
        JwtService.TokenInfo tokenInfo = jwtService.generate(loginUser);
        user.setLastLoginAt(java.time.Instant.now());
        userRepository.save(user);
        auditLogService.record(new AuditLogService.AuditEntry(
                tenantId, user.getId(), username, "认证", "登录",
                "登录成功", "/api/auth/login", "POST", null,
                SystemConstants.RESULT_SUCCESS, null, ip, null));
        return new LoginResponse(tokenInfo.value(), "Bearer", jwtService.getExpirationSeconds(),
                user.getId(), user.getUsername(), user.getRealName());
    }

    public void logout(String authorizationHeader) {
        var current = SecurityUtils.currentUserOptional().orElse(null);
        if (StringUtils.hasText(authorizationHeader) && authorizationHeader.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.parse(authorizationHeader.substring(7));
                tokenBlacklist.revoke(claims.getId(), claims.getExpiration().toInstant());
            } catch (Exception ignored) {
                // 令牌已失效时登出仍视为成功
            }
        }
        if (current != null) {
            auditLogService.record(new AuditLogService.AuditEntry(
                    current.getTenantId(), current.getId(), current.getUsername(), "认证", "退出登录",
                    "退出登录", "/api/auth/logout", "POST", null,
                    SystemConstants.RESULT_SUCCESS, null, null, null));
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
                permissionService.menusForUser(user)
        );
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
