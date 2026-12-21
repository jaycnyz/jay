package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizConstructionSite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface BizConstructionSiteRepository extends JpaRepository<BizConstructionSite, Long>,
        JpaSpecificationExecutor<BizConstructionSite> {

    Optional<BizConstructionSite> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    List<BizConstructionSite> findByTenantIdAndCustomerIdOrderByIdAsc(Long tenantId, Long customerId);
}
