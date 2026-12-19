package com.concrete.platform.modules.system.service;

import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.entity.SysPermission;
import com.concrete.platform.modules.system.entity.SysUser;
import com.concrete.platform.modules.system.repository.RbacRepository;
import com.concrete.platform.modules.system.repository.SysPermissionRepository;
import com.concrete.platform.modules.system.repository.SysUserRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 组装登录态用户（角色、权限、数据范围），供登录与 JWT 鉴权使用。
 */
@Service
public class UserAuthService {

    private final SysUserRepository userRepository;
    private final SysPermissionRepository permissionRepository;
    private final RbacRepository rbacRepository;
    private final AppProperties appProperties;

    public UserAuthService(SysUserRepository userRepository,
                           SysPermissionRepository permissionRepository,
                           RbacRepository rbacRepository,
                           AppProperties appProperties) {
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
        this.rbacRepository = rbacRepository;
        this.appProperties = appProperties;
    }

    public LoginUser loadByUsername(String username) {
        long tenantId = appProperties.getTenant().getDefaultId();
        return userRepository.findByTenantIdAndUsername(tenantId, username)
                .map(this::toLoginUser)
                .orElse(null);
    }

    public LoginUser loadById(Long userId) {
        long tenantId = appProperties.getTenant().getDefaultId();
        return userRepository.findByIdAndTenantId(userId, tenantId)
                .map(this::toLoginUser)
                .orElse(null);
    }

    private LoginUser toLoginUser(SysUser user) {
        List<RbacRepository.RoleRow> roleRows = rbacRepository.findRolesByUserId(user.getId());
        List<String> roleCodes = roleRows.stream().map(RbacRepository.RoleRow::code).toList();

        Set<String> permissions = new LinkedHashSet<>();
        boolean isAdmin = roleCodes.contains(LoginUser.ROLE_ADMIN);
        if (isAdmin) {
            List<SysPermission> enabled = permissionRepository
                    .findByTenantIdAndStatusOrderBySortOrderAscIdAsc(user.getTenantId(), SystemConstants.STATUS_ENABLED);
            enabled.forEach(p -> permissions.add(p.getCode()));
        } else {
            permissions.addAll(rbacRepository.findPermissionCodesByUserId(user.getId()));
        }

        String dataScope = resolveDataScope(roleRows, isAdmin);
        boolean enabled = SystemConstants.STATUS_ENABLED.equals(user.getStatus());
        return new LoginUser(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                user.getRealName(),
                user.getTenantId(),
                user.getOrgId(),
                user.getSiteId(),
                enabled,
                roleCodes,
                permissions,
                dataScope,
                user.getTokenVersion() == null ? 0L : user.getTokenVersion(),
                Boolean.TRUE.equals(user.getMustChangePassword())
        );
    }

    private String resolveDataScope(List<RbacRepository.RoleRow> roleRows, boolean isAdmin) {
        if (isAdmin) {
            return LoginUser.SCOPE_ALL;
        }
        String scope = LoginUser.SCOPE_SELF;
        for (RbacRepository.RoleRow role : roleRows) {
            if (SystemConstants.SCOPE_ALL.equals(role.dataScope())) {
                return LoginUser.SCOPE_ALL;
            }
            if (SystemConstants.SCOPE_SITE.equals(role.dataScope())) {
                scope = LoginUser.SCOPE_SITE;
            }
        }
        return scope;
    }
}
