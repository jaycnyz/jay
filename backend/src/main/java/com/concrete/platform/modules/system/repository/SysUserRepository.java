package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface SysUserRepository extends JpaRepository<SysUser, Long>, JpaSpecificationExecutor<SysUser> {

    Optional<SysUser> findByTenantIdAndUsername(Long tenantId, String username);

    Optional<SysUser> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndUsername(Long tenantId, String username);

    boolean existsByTenantIdAndUsernameAndIdNot(Long tenantId, String username, Long id);

    long countByOrgId(Long orgId);

    long countBySiteId(Long siteId);
}
