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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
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

    public List<RoleBrief> options() {
        long tenantId = appProperties.getTenant().getDefaultId();
        return roleRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(r -> SystemConstants.STATUS_ENABLED.equals(r.getStatus()))
                .map(r -> new RoleBrief(r.getId(), r.getCode(), r.getName()))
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
        if (roleRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("角色编码已存在");
        }
        String dataScope = validateDataScope(request.dataScope());
        String status = validateStatus(request.status());
        List<Long> permissionIds = validatePermissionIds(request.permissionIds());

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
            if (roleRepository.existsByTenantIdAndCodeAndIdNot(role.getTenantId(), code, id)) {
                throw BizException.conflict("角色编码已存在");
            }
            role.setCode(code);
        }

        List<Long> permissionIds = request.permissionIds() == null ? null
                : validatePermissionIds(request.permissionIds());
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
        SysRole role = findRole(id);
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
        List<SysPermission> found = permissionRepository.findAllById(distinct).stream()
                .filter(p -> tenantId == p.getTenantId())
                .toList();
        if (found.size() != distinct.size()) {
            throw BizException.badRequest("存在无效的权限项");
        }
        return distinct;
    }

    private RoleVo toVo(SysRole role, List<Long> permissionIds) {
        return new RoleVo(role.getId(), role.getCode(), role.getName(), role.getDescription(),
                role.getDataScope(), role.getStatus(), role.getBuiltIn(), permissionIds, role.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
