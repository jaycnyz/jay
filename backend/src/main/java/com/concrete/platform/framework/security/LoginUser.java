package com.concrete.platform.framework.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 登录态用户，包含角色、权限编码与数据范围（多站隔离预留）。
 */
public class LoginUser implements UserDetails {

    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_SITE = "SITE";
    public static final String SCOPE_SELF = "SELF";
    public static final String ROLE_ADMIN = "ADMIN";

    private final Long id;
    private final String username;
    private final String passwordHash;
    private final String realName;
    private final Long tenantId;
    private final Long orgId;
    private final Long siteId;
    private final boolean enabled;
    private final List<String> roles;
    private final Set<String> permissions;
    private final String dataScope;
    private final long tokenVersion;
    private final boolean mustChangePassword;

    public LoginUser(Long id, String username, String passwordHash, String realName, Long tenantId,
                     Long orgId, Long siteId, boolean enabled, List<String> roles,
                     Set<String> permissions, String dataScope, long tokenVersion, boolean mustChangePassword) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.realName = realName;
        this.tenantId = tenantId;
        this.orgId = orgId;
        this.siteId = siteId;
        this.enabled = enabled;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
        this.permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
        this.dataScope = dataScope == null ? SCOPE_SELF : dataScope;
        this.tokenVersion = tokenVersion;
        this.mustChangePassword = mustChangePassword;
    }

    public Long getId() {
        return id;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    public String getRealName() {
        return realName;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getOrgId() {
        return orgId;
    }

    public Long getSiteId() {
        return siteId;
    }

    public List<String> getRoles() {
        return roles;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public String getDataScope() {
        return dataScope;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public boolean isAdmin() {
        return roles.contains(ROLE_ADMIN);
    }

    public boolean isAllScope() {
        return SCOPE_ALL.equals(dataScope) || isAdmin();
    }

    public boolean hasPermission(String code) {
        return permissions.contains(code);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return permissions.stream().map(SimpleGrantedAuthority::new).toList();
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
}
