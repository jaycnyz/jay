package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysPermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SysPermissionRepository extends JpaRepository<SysPermission, Long> {

    List<SysPermission> findByTenantIdOrderBySortOrderAscIdAsc(Long tenantId);

    List<SysPermission> findByTenantIdAndStatusOrderBySortOrderAscIdAsc(Long tenantId, String status);
}
