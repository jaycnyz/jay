package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long>, JpaSpecificationExecutor<Supplier> {
    Optional<Supplier> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndSiteIdAndCode(Long tenantId, Long siteId, String code);
    boolean existsByTenantIdAndSiteIdAndCodeAndIdNot(Long tenantId, Long siteId, String code, Long id);
    List<Supplier> findByTenantIdAndSiteIdOrderByIdAsc(Long tenantId, Long siteId);
}
