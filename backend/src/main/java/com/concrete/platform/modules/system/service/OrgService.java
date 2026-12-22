package com.concrete.platform.modules.system.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.framework.security.SecurityUtils;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgNode;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgOption;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgSaveRequest;
import com.concrete.platform.modules.system.entity.SysOrg;
import com.concrete.platform.modules.system.repository.SysOrgRepository;
import com.concrete.platform.modules.system.repository.SysUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class OrgService {

    private final SysOrgRepository orgRepository;
    private final SysUserRepository userRepository;
    private final AppProperties appProperties;

    public OrgService(SysOrgRepository orgRepository,
                      SysUserRepository userRepository,
                      AppProperties appProperties) {
        this.orgRepository = orgRepository;
        this.userRepository = userRepository;
        this.appProperties = appProperties;
    }

    /**
     * 组织树（集团-站点-部门）。非全局数据范围用户仅可见本站子树。
     */
    public List<OrgNode> tree() {
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysOrg> all = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        List<SysOrg> visible = filterVisible(all, SecurityUtils.currentUser());
        Map<Long, OrgNode> nodes = new LinkedHashMap<>();
        for (SysOrg org : visible) {
            nodes.put(org.getId(), new OrgNode(org.getId(), org.getParentId(), org.getCode(), org.getName(),
                    org.getOrgType(), org.getSortOrder(), org.getStatus(), org.getRemark(), new ArrayList<>()));
        }
        List<OrgNode> roots = new ArrayList<>();
        for (SysOrg org : visible) {
            OrgNode node = nodes.get(org.getId());
            OrgNode parent = org.getParentId() == null ? null : nodes.get(org.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return roots;
    }

    public List<OrgOption> options(String orgType) {
        long tenantId = appProperties.getTenant().getDefaultId();
        List<SysOrg> all = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        List<SysOrg> visible = filterVisible(all, SecurityUtils.currentUser());
        return visible.stream()
                .filter(o -> !StringUtils.hasText(orgType) || orgType.equals(o.getOrgType()))
                .map(o -> new OrgOption(o.getId(), o.getParentId(), o.getCode(), o.getName(), o.getOrgType()))
                .toList();
    }

    @Transactional
    public OrgNode create(OrgSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        long tenantId = appProperties.getTenant().getDefaultId();
        String code = request.code().trim();
        String orgType = validateOrgType(request.orgType());
        String status = validateStatus(request.status());
        if (orgRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("组织编码已存在");
        }
        Long parentId = request.parentId();
        SysOrg parent = null;
        if (parentId != null) {
            parent = orgRepository.findByIdAndTenantId(parentId, tenantId)
                    .orElseThrow(() -> BizException.badRequest("上级组织不存在"));
            assertParentAllowed(current, parent);
        } else if (!current.isAllScope()) {
            throw BizException.forbidden("仅全局数据范围用户可创建根组织");
        }
        validateHierarchy(parent, orgType);
        if (!current.isAllScope() && (SystemConstants.ORG_TYPE_GROUP.equals(orgType)
                || SystemConstants.ORG_TYPE_SITE.equals(orgType))) {
            throw BizException.forbidden("仅全局数据范围用户可创建集团或站点");
        }

        SysOrg org = new SysOrg();
        org.setTenantId(tenantId);
        org.setParentId(parentId);
        org.setCode(code);
        org.setName(request.name().trim());
        org.setOrgType(orgType);
        org.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        org.setStatus(status);
        org.setRemark(trimToNull(request.remark()));
        org.setCreatedBy(current.getId());
        org.setUpdatedBy(current.getId());
        orgRepository.save(org);
        return toNode(org);
    }

    @Transactional
    public OrgNode update(Long id, OrgSaveRequest request) {
        LoginUser current = SecurityUtils.currentUser();
        SysOrg org = findOrg(id);
        assertWithinScope(current, org);
        String code = request.code().trim();
        String orgType = validateOrgType(request.orgType());
        String status = validateStatus(request.status());
        if (orgRepository.existsByTenantIdAndCodeAndIdNot(org.getTenantId(), code, id)) {
            throw BizException.conflict("组织编码已存在");
        }
        Long parentId = request.parentId();
        if (Objects.equals(parentId, id)) {
            throw BizException.badRequest("上级组织不能是自身");
        }
        SysOrg parent = null;
        if (parentId != null) {
            parent = orgRepository.findByIdAndTenantId(parentId, org.getTenantId())
                    .orElseThrow(() -> BizException.badRequest("上级组织不存在"));
            if (isDescendant(parentId, id, org.getTenantId())) {
                throw BizException.badRequest("上级组织不能是自身的下级组织");
            }
            assertParentAllowed(current, parent);
        } else if (!current.isAllScope()) {
            throw BizException.forbidden("仅全局数据范围用户可调整根组织");
        }
        validateHierarchy(parent, orgType);
        if (!orgType.equals(org.getOrgType())) {
            if (orgRepository.existsByParentId(id)) {
                throw BizException.badRequest("存在下级组织时不可修改组织类型");
            }
            if (SystemConstants.ORG_TYPE_SITE.equals(org.getOrgType())
                    && !SystemConstants.ORG_TYPE_SITE.equals(orgType)
                    && userRepository.countBySiteId(id) > 0) {
                throw BizException.badRequest("站点已被用户引用，不可修改组织类型");
            }
        }
        if (!current.isAllScope() && (SystemConstants.ORG_TYPE_GROUP.equals(orgType)
                || SystemConstants.ORG_TYPE_SITE.equals(orgType))) {
            throw BizException.forbidden("仅全局数据范围用户可设置为集团或站点类型");
        }

        String previousType = org.getOrgType();
        org.setParentId(parentId);
        org.setCode(code);
        org.setName(request.name().trim());
        org.setOrgType(orgType);
        org.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        org.setStatus(status);
        org.setRemark(trimToNull(request.remark()));
        org.setUpdatedBy(current.getId());
        orgRepository.save(org);
        syncSubtreeUserSiteId(org, previousType, current.getId());
        return toNode(org);
    }

    /**
     * 同步组织子树内用户的 site_id：
     * - 部门移动到其他站点：更新为该部门当前所属站点；
     * - 部门升级为站点（DEPARTMENT -> SITE）：更新为新站点自身 ID；
     * - 其余情况无需变更。
     */
    private void syncSubtreeUserSiteId(SysOrg org, String previousType, Long operatorId) {
        if (SystemConstants.ORG_TYPE_GROUP.equals(org.getOrgType())) {
            return;
        }
        List<SysOrg> all = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(org.getTenantId());
        Set<Long> subtreeIds = collectSubtreeIds(all, org.getId());
        if (subtreeIds.isEmpty()) {
            return;
        }
        if (SystemConstants.ORG_TYPE_SITE.equals(org.getOrgType())) {
            if (!SystemConstants.ORG_TYPE_SITE.equals(previousType)) {
                userRepository.updateSiteIdByOrgIds(subtreeIds, org.getId(), operatorId);
            }
            return;
        }
        Map<Long, SysOrg> orgMap = new HashMap<>();
        all.forEach(item -> orgMap.put(item.getId(), item));
        SysOrg current = orgMap.getOrDefault(org.getId(), org);
        Set<Long> visited = new HashSet<>();
        Long siteId = null;
        while (current != null && visited.add(current.getId())) {
            if (SystemConstants.ORG_TYPE_SITE.equals(current.getOrgType())) {
                siteId = current.getId();
                break;
            }
            current = current.getParentId() == null ? null : orgMap.get(current.getParentId());
        }
        if (siteId == null) {
            return;
        }
        userRepository.updateSiteIdByOrgIds(subtreeIds, siteId, operatorId);
    }

    @Transactional
    public void delete(Long id) {
        LoginUser current = SecurityUtils.currentUser();
        SysOrg org = findOrg(id);
        assertWithinScope(current, org);
        if (org.getParentId() == null) {
            throw BizException.badRequest("根组织不可删除");
        }
        if (orgRepository.existsByParentId(id)) {
            throw BizException.conflict("存在下级组织，无法删除");
        }
        if (userRepository.countByOrgId(id) > 0 || userRepository.countBySiteId(id) > 0) {
            throw BizException.conflict("组织下存在用户，无法删除");
        }
        orgRepository.delete(org);
    }

    private SysOrg findOrg(Long id) {
        return orgRepository.findByIdAndTenantId(id, appProperties.getTenant().getDefaultId())
                .orElseThrow(() -> BizException.notFound("组织不存在"));
    }

    private List<SysOrg> filterVisible(List<SysOrg> all, LoginUser current) {
        if (current.isAllScope()) {
            return all;
        }
        if (!LoginUser.SCOPE_SITE.equals(current.getDataScope()) || current.getSiteId() == null) {
            return List.of();
        }
        Set<Long> siteSubtree = collectSubtreeIds(all, current.getSiteId());
        if (siteSubtree.isEmpty()) {
            return List.of();
        }
        return all.stream().filter(o -> siteSubtree.contains(o.getId())).toList();
    }

    private Set<Long> collectSubtreeIds(List<SysOrg> all, Long rootId) {
        Map<Long, List<SysOrg>> childrenMap = new HashMap<>();
        all.forEach(o -> childrenMap.computeIfAbsent(o.getParentId(), k -> new ArrayList<>()).add(o));
        Set<Long> ids = new HashSet<>();
        List<Long> queue = new ArrayList<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            Long currentId = queue.remove(0);
            if (ids.add(currentId)) {
                childrenMap.getOrDefault(currentId, List.of()).stream()
                        .sorted(Comparator.comparing(SysOrg::getSortOrder).thenComparing(SysOrg::getId))
                        .forEach(child -> queue.add(child.getId()));
            }
        }
        return ids;
    }

    private void assertWithinScope(LoginUser current, SysOrg org) {
        if (current.isAllScope()) {
            return;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope()) && current.getSiteId() != null) {
            List<SysOrg> all = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(current.getTenantId());
            if (collectSubtreeIds(all, current.getSiteId()).contains(org.getId())) {
                return;
            }
        }
        throw BizException.forbidden("无权操作该组织");
    }

    private void assertParentAllowed(LoginUser current, SysOrg parent) {
        if (current.isAllScope()) {
            return;
        }
        assertWithinScope(current, parent);
    }

    private boolean isDescendant(Long candidateId, Long orgId, Long tenantId) {
        List<SysOrg> all = orgRepository.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        Map<Long, Long> parentMap = new HashMap<>();
        all.forEach(o -> parentMap.put(o.getId(), o.getParentId()));
        Long cursor = candidateId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null && visited.add(cursor)) {
            if (cursor.equals(orgId)) {
                return true;
            }
            cursor = parentMap.get(cursor);
        }
        return false;
    }

    /**
     * 组织层级约束：集团为根，集团下只能建站点，站点/部门下只能建部门。
     */
    private void validateHierarchy(SysOrg parent, String childType) {
        if (parent == null) {
            if (!SystemConstants.ORG_TYPE_GROUP.equals(childType)) {
                throw BizException.badRequest("根组织类型必须为集团");
            }
            return;
        }
        String parentType = parent.getOrgType();
        boolean valid;
        if (SystemConstants.ORG_TYPE_SITE.equals(childType)) {
            valid = SystemConstants.ORG_TYPE_GROUP.equals(parentType);
        } else if (SystemConstants.ORG_TYPE_DEPARTMENT.equals(childType)) {
            valid = SystemConstants.ORG_TYPE_SITE.equals(parentType)
                    || SystemConstants.ORG_TYPE_DEPARTMENT.equals(parentType);
        } else {
            valid = false;
        }
        if (!valid) {
            throw BizException.badRequest("组织层级不合法：集团下只能建站点，站点或部门下只能建部门");
        }
    }

    private String validateOrgType(String orgType) {
        String normalized = orgType == null ? "" : orgType.trim();
        if (!SystemConstants.ORG_TYPES.contains(normalized)) {
            throw BizException.badRequest("组织类型仅支持 GROUP / SITE / DEPARTMENT");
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

    private OrgNode toNode(SysOrg org) {
        return new OrgNode(org.getId(), org.getParentId(), org.getCode(), org.getName(), org.getOrgType(),
                org.getSortOrder(), org.getStatus(), org.getRemark(), List.of());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
