package com.concrete.platform.modules.system.service;

import com.concrete.platform.framework.config.AppProperties;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.system.SystemConstants;
import com.concrete.platform.modules.system.dto.PermissionDtos.MenuNode;
import com.concrete.platform.modules.system.dto.PermissionDtos.PermissionVo;
import com.concrete.platform.modules.system.entity.SysPermission;
import com.concrete.platform.modules.system.repository.SysPermissionRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PermissionService {

    private final SysPermissionRepository permissionRepository;
    private final AppProperties appProperties;

    public PermissionService(SysPermissionRepository permissionRepository, AppProperties appProperties) {
        this.permissionRepository = permissionRepository;
        this.appProperties = appProperties;
    }

    /**
     * 全量权限树（含菜单与按钮），用于角色授权界面。
     */
    public List<PermissionVo> tree() {
        List<SysPermission> all = permissionRepository
                .findByTenantIdOrderBySortOrderAscIdAsc(appProperties.getTenant().getDefaultId());
        Map<Long, PermissionVo> nodes = new LinkedHashMap<>();
        for (SysPermission p : all) {
            nodes.put(p.getId(), new PermissionVo(p.getId(), p.getParentId(), p.getCode(), p.getName(),
                    p.getType(), p.getPath(), p.getComponent(), p.getIcon(), p.getSortOrder(), p.getStatus(),
                    new ArrayList<>()));
        }
        List<PermissionVo> roots = new ArrayList<>();
        for (SysPermission p : all) {
            PermissionVo node = nodes.get(p.getId());
            PermissionVo parent = p.getParentId() == null ? null : nodes.get(p.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return roots;
    }

    /**
     * 当前用户可见菜单树（仅 MENU 类型且已授权）。
     */
    public List<MenuNode> menusForUser(LoginUser user) {
        long tenantId = user.getTenantId() == null ? appProperties.getTenant().getDefaultId() : user.getTenantId();
        List<SysPermission> enabled = permissionRepository
                .findByTenantIdAndStatusOrderBySortOrderAscIdAsc(tenantId, SystemConstants.STATUS_ENABLED);
        List<SysPermission> visible = enabled.stream()
                .filter(p -> SystemConstants.PERMISSION_TYPE_MENU.equals(p.getType()))
                .filter(p -> user.isAdmin() || user.hasPermission(p.getCode()))
                .sorted(Comparator.comparing(SysPermission::getSortOrder).thenComparing(SysPermission::getId))
                .toList();
        Map<Long, MenuNode> nodes = new LinkedHashMap<>();
        for (SysPermission p : visible) {
            nodes.put(p.getId(), new MenuNode(p.getId(), p.getParentId(), p.getCode(), p.getName(),
                    p.getType(), p.getPath(), p.getComponent(), p.getIcon(), p.getSortOrder(), new ArrayList<>()));
        }
        List<MenuNode> roots = new ArrayList<>();
        for (SysPermission p : visible) {
            MenuNode node = nodes.get(p.getId());
            MenuNode parent = p.getParentId() == null ? null : nodes.get(p.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return roots;
    }
}
