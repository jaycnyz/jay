package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysDictType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysDictTypeRepository extends JpaRepository<SysDictType, Long> {

    List<SysDictType> findByTenantIdOrderByIdAsc(Long tenantId);

    Optional<SysDictType> findByIdAndTenantId(Long id, Long tenantId);

    Optional<SysDictType> findByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);
}
