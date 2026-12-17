package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysRoleRepository extends JpaRepository<SysRole, Long> {

    List<SysRole> findByTenantIdOrderByIdAsc(Long tenantId);

    Optional<SysRole> findByIdAndTenantId(Long id, Long tenantId);

    Optional<SysRole> findByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);
}
