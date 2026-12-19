package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleBrief;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleSaveRequest;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleVo;
import com.concrete.platform.modules.system.entity.SysPermission;
import com.concrete.platform.modules.system.entity.SysRole;
import com.concrete.platform.modules.system.repository.RbacRepository;
import com.concrete.platform.modules.system.repository.SysPermissionRepository;
import com.concrete.platform.modules.system.repository.SysRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RoleService {

    private final SysRoleRepository roleRepository;
    private final SysPermissionRepository permissionRepository;
    private final RbacRepository rbacRepository;
    private final AppProperties appProperties;

    public RoleService(SysRoleRepository roleRepository,
                       SysPermissionRepository permissionRepository,
                       RbacRepository rbacRepository,
                       AppProperties appProperties) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rbacRepository = rbacRepository;
        this.appProperties = appProperties;
    }

    public List<RoleVo> list(String keyword) {
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysRole> roles = roleRepository.findByTenantIdOrderByIdAsc(tenantId);
        List<SysRole> filtered = roles.stream()
                .filter(r -> !StringUtils.hasText(keyword)
                        || r.getCode().toLowerCase().contains(keyword.trim().toLowerCase())
                        || r.getName().toLowerCase().contains(keyword.trim().toLowerCase()))
                .toList();
        Map<Long, List<Long>> permissionMap = rbacRepository
                .findPermissionIdsByRoleIds(filtered.stream().map(SysRole::getId).toList());
        return filtered.stream().map(r -> toVo(r, permissionMap.getOrDefault(r.getId(), List.of()))).toList();
    }

    /**
     * 可分配角色下拉：非管理员仅能看到自己有权授予的角色（排除 ADMIN 及超出自身权限/数据范围的角色）。
     */
    public List<RoleBrief> options() {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysRole> enabled = roleRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(r -> SystemConstants.STATUS_ENABLED.equals(r.getStatus()))
                .toList();
        if (current.isAdmin()) {
            return enabled.stream().map(this::toBrief).toList();
        }
        Map<Long, Set<String>> rolePermissions = rbacRepository
                .findPermissionCodesByRoleIds(enabled.stream().map(SysRole::getId).toList());
        return enabled.stream()
                .filter(role -> isAssignable(current, role, rolePermissions.getOrDefault(role.getId(), Set.of())))
                .map(this::toBrief)
                .toList();
    }

    @Transactional
    public RoleVo create(RoleSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        String code = request.code().trim().toUpperCase();
        if (!code.matches("^[A-Z0-9_]{2,64}$")) {
            throw BizException.badRequest("角色编码仅支持 2-64 位大写字母、数字与下划线");
        }
        if (LoginUser.ROLE_ADMIN.equals(code) && !current.isAdmin()) {
            throw BizException.forbidden("无权创建管理员角色");
        }
        if (roleRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("角色编码已存在");
        }
        String dataScope = validateDataScope(request.dataScope());
        String status = validateStatus(request.status());
        List<Long> permissionIds = validatePermissionIds(request.permissionIds());
        assertPermissionBoundary(current, dataScope, permissionIds);

        SysRole role = new SysRole();
        role.setTenantId(tenantId);
        role.setCode(code);
        role.setName(request.name().trim());
        role.setDescription(trimToNull(request.description()));
        role.setDataScope(dataScope);
        role.setStatus(status);
        role.setBuiltIn(false);
        role.setCreatedBy(current.getId());
        role.setUpdatedBy(current.getId());
        roleRepository.save(role);
        rbacRepository.replaceRolePermissions(role.getId(), permissionIds);
        return toVo(role, permissionIds);
    }

    @Transactional
    public RoleVo update(Long id, RoleSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysRole role = findRole(id);
        assertCanManageRole(current, role);

        String code = request.code().trim().toUpperCase();
        String dataScope = validateDataScope(request.dataScope());
        String status = validateStatus(request.status());

        if (Boolean.TRUE.equals(role.getBuiltIn())) {
            if (!role.getCode().equals(code)) {
                throw BizException.badRequest("内置角色编码不可修改");
            }
            if (!SystemConstants.SCOPE_ALL.equals(dataScope)) {
                throw BizException.badRequest("内置管理员角色的数据范围必须为全部");
            }
            if (!SystemConstants.STATUS_ENABLED.equals(status)) {
                throw BizException.badRequest("内置管理员角色不可停用");
            }
        } else {
            if (!code.matches("^[A-Z0-9_]{2,64}$")) {
                throw BizException.badRequest("角色编码仅支持 2-64 位大写字母、数字与下划线");
            }
            if (LoginUser.ROLE_ADMIN.equals(code) && !current.isAdmin()) {
                throw BizException.forbidden("无权使用管理员角色编码");
            }
            if (roleRepository.existsByTenantIdAndCodeAndIdNot(role.getTenantId(), code, id)) {
                throw BizException.conflict("角色编码已存在");
            }
            role.setCode(code);
        }

        // 内置 ADMIN 角色始终拥有全部权限，忽略请求中的权限列表，避免误清空权限映射
        List<Long> permissionIds;
        if (Boolean.TRUE.equals(role.getBuiltIn())) {
            permissionIds = null;
        } else {
            permissionIds = request.permissionIds() == null ? null
                    : validatePermissionIds(request.permissionIds());
            assertPermissionBoundary(current, dataScope, permissionIds);
        }
        role.setName(request.name().trim());
        role.setDescription(trimToNull(request.description()));
        role.setDataScope(dataScope);
        role.setStatus(status);
        role.setUpdatedBy(current.getId());
        roleRepository.save(role);
        if (permissionIds != null) {
            rbacRepository.replaceRolePermissions(role.getId(), permissionIds);
        }
        List<Long> currentPermissionIds = permissionIds == null
                ? rbacRepository.findPermissionIdsByRoleId(role.getId()) : permissionIds;
        return toVo(role, currentPermissionIds);
    }

    @Transactional
    public void delete(Long id) {
        LoginUser current = SecurityUtils.currentUser();
        SysRole role = findRole(id);
        assertCanManageRole(current, role);
        if (Boolean.TRUE.equals(role.getBuiltIn())) {
            throw BizException.badRequest("内置角色不可删除");
        }
        if (rbacRepository.countUsersByRoleId(id) > 0) {
            throw BizException.conflict("角色已分配用户，无法删除");
        }
        roleRepository.delete(role);
    }

    private SysRole findRole(Long id) {
        return roleRepository.findByIdAndTenantId(id, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("角色不存在"));
    }

    private boolean isAssignable(LoginUser current, SysRole role, Set<String> rolePermissions) {
        if (Boolean.TRUE.equals(role.getBuiltIn()) || LoginUser.ROLE_ADMIN.equals(role.getCode())) {
            return false;
        }
        if (SystemConstants.scopeRank(role.getDataScope()) > SystemConstants.scopeRank(current.getDataScope())) {
            return false;
        }
        return current.getPermissions().containsAll(rolePermissions);
    }

    /**
     * 角色管理边界：非管理员不能管理内置角色、自己持有的角色以及权限/数据范围超出自身的角色。
     */
    private void assertCanManageRole(LoginUser current, SysRole role) {
        if (current.isAdmin()) {
            return;
        }
        if (Boolean.TRUE.equals(role.getBuiltIn()) || LoginUser.ROLE_ADMIN.equals(role.getCode())) {
            throw BizException.forbidden("无权管理内置管理员角色");
        }
        if (rbacRepository.findRoleIdsByUserId(current.getId()).contains(role.getId())) {
            throw BizException.forbidden("不能修改或删除自己持有的角色");
        }
        if (SystemConstants.scopeRank(role.getDataScope()) > SystemConstants.scopeRank(current.getDataScope())) {
            throw BizException.forbidden("无权管理数据范围超出自身的角色");
        }
        Set<String> existingPermissions = rbacRepository
                .findPermissionCodesByRoleIds(List.of(role.getId()))
                .getOrDefault(role.getId(), Set.of());
        if (!current.getPermissions().containsAll(existingPermissions)) {
            throw BizException.forbidden("无权管理权限超出自身的角色");
        }
    }

    /**
     * 非管理员只能授予自身拥有的权限与不超过自身的数据范围。
     */
    private void assertPermissionBoundary(LoginUser current, String dataScope, List<Long> permissionIds) {
        if (current.isAdmin()) {
            return;
        }
        if (SystemConstants.scopeRank(dataScope) > SystemConstants.scopeRank(current.getDataScope())) {
            throw BizException.forbidden("不能设置超出自身的数据范围");
        }
        if (permissionIds == null || permissionIds.isEmpty()) {
            return;
        }
        List<SysPermission> permissions = permissionRepository.findAllById(permissionIds);
        Set<String> codes = permissions.stream().map(SysPermission::getCode).collect(Collectors.toSet());
        if (!current.getPermissions().containsAll(codes)) {
            throw BizException.forbidden("不能授予超出自身的权限");
        }
    }

    private String validateDataScope(String dataScope) {
        String normalized = dataScope == null ? "" : dataScope.trim();
        if (!SystemConstants.DATA_SCOPES.contains(normalized)) {
            throw BizException.badRequest("数据范围仅支持 ALL / SITE / SELF");
        }
        return normalized;
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private List<Long> validatePermissionIds(List<Long> permissionIds) {
        if (permissionIds == null || permissionIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinct = permissionIds.stream().filter(Objects::nonNull).distinct().toList();
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysPermission> all = permissionRepository.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        Map<Long, SysPermission> byId = new HashMap<>();
        all.forEach(p -> byId.put(p.getId(), p));
        if (!byId.keySet().containsAll(distinct)) {
            throw BizException.badRequest("存在无效的权限项");
        }
        for (Long permissionId : distinct) {
            SysPermission permission = byId.get(permissionId);
            // 按钮权限必须同时勾选所属菜单权限，避免产生无法访问的孤立按钮权限
            if (SystemConstants.PERMISSION_TYPE_BUTTON.equals(permission.getType())
                    && permission.getParentId() != null
                    && !distinct.contains(permission.getParentId())) {
                throw BizException.badRequest("按钮权限必须同时包含所属菜单权限：" + permission.getName());
            }
        }
        return distinct;
    }

    private RoleVo toVo(SysRole role, List<Long> permissionIds) {
        return new RoleVo(role.getId(), role.getCode(), role.getName(), role.getDescription(),
                role.getDataScope(), role.getStatus(), role.getBuiltIn(), permissionIds, role.getCreatedAt());
    }

    private RoleBrief toBrief(SysRole role) {
        return new RoleBrief(role.getId(), role.getCode(), role.getName());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
