package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleBrief;
import com.concrete.platform.modules.system.dto.UserDtos.StatusUpdateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserCreateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserUpdateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserVo;
import com.concrete.platform.modules.system.entity.SysOrg;
import com.concrete.platform.modules.system.entity.SysRole;
import com.concrete.platform.modules.system.entity.SysUser;
import com.concrete.platform.modules.system.repository.RbacRepository;
import com.concrete.platform.modules.system.repository.SysOrgRepository;
import com.concrete.platform.modules.system.repository.SysRoleRepository;
import com.concrete.platform.modules.system.repository.SysUserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserService {

    private static final String BUILT_IN_ADMIN_USERNAME = "admin";

    private final SysUserRepository userRepository;
    private final SysOrgRepository orgRepository;
    private final SysRoleRepository roleRepository;
    private final RbacRepository rbacRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;

    public UserService(SysUserRepository userRepository,
                       SysOrgRepository orgRepository,
                       SysRoleRepository roleRepository,
                       RbacRepository rbacRepository,
                       PasswordEncoder passwordEncoder,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.orgRepository = orgRepository;
        this.roleRepository = roleRepository;
        this.rbacRepository = rbacRepository;
        this.passwordEncoder = passwordEncoder;
        this.appProperties = appProperties;
    }

    public PageResult<UserVo> page(int page, int size, String keyword, String status, Long orgId, Long siteId) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();

        Specification<SysUser> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("realName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern)
                ));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (orgId != null) {
                predicates.add(cb.equal(root.get("orgId"), orgId));
            }
            if (siteId != null) {
                predicates.add(cb.equal(root.get("siteId"), siteId));
            }
            if (!current.isAllScope()) {
                if (LoginUser.SCOPE_SITE.equals(current.getDataScope()) && current.getSiteId() != null) {
                    predicates.add(cb.equal(root.get("siteId"), current.getSiteId()));
                } else if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(cb.equal(root.get("id"), current.getId()));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        PageRequest pageRequest = PageRequest.of(normalizedPage - 1, normalizedSize,
                Sort.by(Sort.Direction.ASC, "id"));
        Page<SysUser> pageResult = userRepository.findAll(spec, pageRequest);
        List<UserVo> list = toVoList(pageResult.getContent());
        return PageResult.of(list, pageResult.getTotalElements(), normalizedPage, normalizedSize);
    }

    public UserVo get(Long id) {
        SysUser user = findUser(id);
        assertCanAccess(SecurityUtils.currentUser(), user);
        return toVoList(List.of(user)).get(0);
    }

    @Transactional
    public UserVo create(UserCreateRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        String username = request.username().trim();
        if (userRepository.existsByTenantIdAndUsername(tenantId, username)) {
            throw BizException.conflict("用户名已存在");
        }
        OrgRef org = resolveOrgAndSite(request.orgId(), request.siteId());
        assertSiteScope(current, org.siteId());
        List<Long> roleIds = validateRoleIds(current, request.roleIds());

        SysUser user = new SysUser();
        user.setTenantId(tenantId);
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRealName(request.realName().trim());
        user.setPhone(trimToNull(request.phone()));
        user.setEmail(trimToNull(request.email()));
        user.setOrgId(org.orgId());
        user.setSiteId(org.siteId());
        user.setStatus(SystemConstants.STATUS_ENABLED);
        user.setCreatedBy(current.getId());
        user.setUpdatedBy(current.getId());
        userRepository.save(user);
        rbacRepository.replaceUserRoles(user.getId(), roleIds);
        return toVoList(List.of(user)).get(0);
    }

    @Transactional
    public UserVo update(Long id, UserUpdateRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysUser user = findUser(id);
        assertCanManageTarget(current, user);
        OrgRef org = resolveOrgAndSite(request.orgId(), request.siteId());
        assertSiteScope(current, org.siteId());
        List<Long> roleIds = request.roleIds() == null ? null : validateRoleIds(current, request.roleIds());
        if (BUILT_IN_ADMIN_USERNAME.equals(user.getUsername()) && roleIds != null) {
            Long adminRoleId = roleRepository
                    .findByTenantIdAndCode(user.getTenantId(), LoginUser.ROLE_ADMIN)
                    .map(SysRole::getId)
                    .orElse(null);
            if (adminRoleId == null || !roleIds.contains(adminRoleId)) {
                throw BizException.badRequest("不能移除内置管理员的管理员角色");
            }
        }
        user.setRealName(request.realName().trim());
        user.setPhone(trimToNull(request.phone()));
        user.setEmail(trimToNull(request.email()));
        user.setOrgId(org.orgId());
        user.setSiteId(org.siteId());
        user.setUpdatedBy(current.getId());
        userRepository.save(user);
        if (roleIds != null) {
            rbacRepository.replaceUserRoles(user.getId(), roleIds);
        }
        return toVoList(List.of(user)).get(0);
    }

    @Transactional
    public void updateStatus(Long id, StatusUpdateRequest request) {
        String status = request.status().trim();
        if (!SystemConstants.STATUSES.contains(status)) {
            throw BizException.badRequest("无效的状态值");
        }
        LoginUser current = SecurityUtils.currentUser();
        SysUser user = findUser(id);
        assertCanManageTarget(current, user);
        if (Objects.equals(user.getId(), current.getId())) {
            throw BizException.badRequest("不能修改自己的启用状态");
        }
        if (BUILT_IN_ADMIN_USERNAME.equals(user.getUsername())) {
            throw BizException.badRequest("不能停用内置管理员");
        }
        user.setStatus(status);
        if (SystemConstants.STATUS_DISABLED.equals(status)) {
            // 停用账号时递增令牌版本，防止重新启用后旧令牌恢复可用
            user.setTokenVersion((user.getTokenVersion() == null ? 0L : user.getTokenVersion()) + 1);
        }
        user.setUpdatedBy(current.getId());
        userRepository.save(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        LoginUser current = SecurityUtils.currentUser();
        SysUser user = findUser(id);
        assertCanManageTarget(current, user);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(true);
        user.setTokenVersion((user.getTokenVersion() == null ? 0L : user.getTokenVersion()) + 1);
        user.setUpdatedBy(current.getId());
        userRepository.save(user);
    }

    @Transactional
    public void delete(Long id) {
        LoginUser current = SecurityUtils.currentUser();
        SysUser user = findUser(id);
        assertCanManageTarget(current, user);
        if (Objects.equals(user.getId(), current.getId())) {
            throw BizException.badRequest("不能删除当前登录用户");
        }
        if (BUILT_IN_ADMIN_USERNAME.equals(user.getUsername())) {
            throw BizException.badRequest("不能删除内置管理员");
        }
        userRepository.delete(user);
    }

    private SysUser findUser(Long id) {
        return userRepository.findByIdAndTenantId(id, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("用户不存在"));
    }

    private record OrgRef(Long orgId, Long siteId) {
    }

    private OrgRef resolveOrgAndSite(Long orgId, Long siteId) {
        long tenantId = appProperties.getTenant().getDefaultId();
        SysOrg org = orgRepository.findByIdAndTenantId(orgId, tenantId)
                .orElseThrow(() -> BizException.badRequest("所属组织不存在"));
        Long orgSiteId = findSiteId(org, tenantId);
        Long resolvedSiteId;
        if (siteId != null) {
            SysOrg site = orgRepository.findByIdAndTenantId(siteId, tenantId)
                    .orElseThrow(() -> BizException.badRequest("所属站点不存在"));
            if (!SystemConstants.ORG_TYPE_SITE.equals(site.getOrgType())) {
                throw BizException.badRequest("所属站点必须是站点类型组织");
            }
            if (orgSiteId == null || !orgSiteId.equals(siteId)) {
                throw BizException.badRequest("所属组织不属于所选站点");
            }
            resolvedSiteId = siteId;
        } else {
            resolvedSiteId = orgSiteId;
        }
        return new OrgRef(org.getId(), resolvedSiteId);
    }

    /**
     * 沿组织父链向上查找最近的站点组织，保证嵌套部门也能正确归属站点。
     */
    private Long findSiteId(SysOrg org, long tenantId) {
        SysOrg cursor = org;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && visited.add(cursor.getId())) {
            if (SystemConstants.ORG_TYPE_SITE.equals(cursor.getOrgType())) {
                return cursor.getId();
            }
            if (cursor.getParentId() == null) {
                break;
            }
            cursor = orgRepository.findByIdAndTenantId(cursor.getParentId(), tenantId).orElse(null);
        }
        return null;
    }

    private List<Long> validateRoleIds(LoginUser current, List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinct = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysRole> found = roleRepository.findAllById(distinct).stream()
                .filter(r -> tenantId == r.getTenantId())
                .toList();
        if (found.size() != distinct.size()) {
            throw BizException.badRequest("存在无效的角色");
        }
        if (current.isAdmin()) {
            return distinct;
        }
        // 权限边界：非管理员只能分配权限与数据范围均不超过自身的非内置角色
        Map<Long, Set<String>> rolePermissions = rbacRepository
                .findPermissionCodesByRoleIds(found.stream().map(SysRole::getId).toList());
        for (SysRole role : found) {
            if (Boolean.TRUE.equals(role.getBuiltIn()) || LoginUser.ROLE_ADMIN.equals(role.getCode())) {
                throw BizException.forbidden("无权分配管理员角色");
            }
            if (SystemConstants.scopeRank(role.getDataScope()) > SystemConstants.scopeRank(current.getDataScope())) {
                throw BizException.forbidden("无权分配超出自身数据范围的角色");
            }
            Set<String> permissions = rolePermissions.getOrDefault(role.getId(), Set.of());
            if (!current.getPermissions().containsAll(permissions)) {
                throw BizException.forbidden("无权分配包含超出自身权限的角色");
            }
        }
        return distinct;
    }

    /**
     * 目标账号管理边界：非管理员除站点/本人范围外，还不能操作内置管理员、拥有 ADMIN 角色的账号，
     * 或当前权限/数据范围高于自身的账号（如重置密码、编辑、启停、删除）。
     */
    private void assertCanManageTarget(LoginUser current, SysUser target) {
        assertCanAccess(current, target);
        if (current.isAdmin()) {
            return;
        }
        if (BUILT_IN_ADMIN_USERNAME.equals(target.getUsername())) {
            throw BizException.forbidden("无权操作内置管理员账号");
        }
        List<RbacRepository.RoleRow> activeRoles = rbacRepository.findRolesByUserId(target.getId());
        if (activeRoles.isEmpty()) {
            return;
        }
        List<Long> activeRoleIds = activeRoles.stream().map(RbacRepository.RoleRow::id).toList();
        for (RbacRepository.RoleRow role : activeRoles) {
            if (LoginUser.ROLE_ADMIN.equals(role.code())) {
                throw BizException.forbidden("无权操作管理员账号");
            }
            if (SystemConstants.scopeRank(role.dataScope()) > SystemConstants.scopeRank(current.getDataScope())) {
                throw BizException.forbidden("无权操作权限高于自身的账号");
            }
        }
        boolean hasBuiltInRole = roleRepository.findAllById(activeRoleIds).stream()
                .anyMatch(role -> Boolean.TRUE.equals(role.getBuiltIn()));
        if (hasBuiltInRole) {
            throw BizException.forbidden("无权操作管理员账号");
        }
        Set<String> targetPermissions = new HashSet<>();
        rbacRepository.findPermissionCodesByRoleIds(activeRoleIds).values().forEach(targetPermissions::addAll);
        if (!current.getPermissions().containsAll(targetPermissions)) {
            throw BizException.forbidden("无权操作权限高于自身的账号");
        }
    }

    /**
     * 数据范围校验（多站隔离预留）：非全局范围用户仅可访问本站/本人范围内的用户。
     */
    private void assertCanAccess(LoginUser current, SysUser target) {
        if (current.isAllScope()) {
            return;
        }
        if (Objects.equals(current.getId(), target.getId())) {
            return;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope())
                && current.getSiteId() != null
                && current.getSiteId().equals(target.getSiteId())) {
            return;
        }
        throw BizException.forbidden("无权访问该用户");
    }

    private void assertSiteScope(LoginUser current, Long targetSiteId) {
        if (current.isAllScope()) {
            return;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope())
                && current.getSiteId() != null
                && current.getSiteId().equals(targetSiteId)) {
            return;
        }
        throw BizException.forbidden("只能管理本站范围内的用户");
    }

    private List<UserVo> toVoList(List<SysUser> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        Collection<Long> userIds = users.stream().map(SysUser::getId).toList();
        Map<Long, List<RbacRepository.UserRoleRow>> roleMap = new HashMap<>();
        rbacRepository.findRolesByUserIds(userIds)
                .forEach(row -> roleMap.computeIfAbsent(row.userId(), k -> new ArrayList<>()).add(row));

        List<Long> orgIds = users.stream()
                .flatMap(u -> java.util.stream.Stream.of(u.getOrgId(), u.getSiteId()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, SysOrg> orgMap = orgRepository.findAllById(orgIds).stream()
                .collect(Collectors.toMap(SysOrg::getId, Function.identity()));

        return users.stream().map(user -> {
            List<RbacRepository.UserRoleRow> roleRows = roleMap.getOrDefault(user.getId(), List.of());
            List<RoleBrief> roles = roleRows.stream()
                    .map(r -> new RoleBrief(r.roleId(), r.roleCode(), r.roleName()))
                    .toList();
            List<Long> roleIds = roleRows.stream().map(RbacRepository.UserRoleRow::roleId).toList();
            SysOrg org = orgMap.get(user.getOrgId());
            SysOrg site = user.getSiteId() == null ? null : orgMap.get(user.getSiteId());
            return new UserVo(
                    user.getId(),
                    user.getUsername(),
                    user.getRealName(),
                    user.getPhone(),
                    user.getEmail(),
                    user.getStatus(),
                    user.getOrgId(),
                    org == null ? null : org.getName(),
                    user.getSiteId(),
                    site == null ? null : site.getName(),
                    roles,
                    roleIds,
                    user.getLastLoginAt(),
                    user.getCreatedAt()
            );
        }).toList();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
