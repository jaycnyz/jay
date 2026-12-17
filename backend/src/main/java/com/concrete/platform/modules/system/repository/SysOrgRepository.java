package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysOrg;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysOrgRepository extends JpaRepository<SysOrg, Long> {

    List<SysOrg> findByTenantIdOrderBySortOrderAscIdAsc(Long tenantId);

    Optional<SysOrg> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    boolean existsByParentId(Long parentId);
}
