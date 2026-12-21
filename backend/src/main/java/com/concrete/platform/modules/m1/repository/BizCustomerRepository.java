package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizCustomer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface BizCustomerRepository extends JpaRepository<BizCustomer, Long>, JpaSpecificationExecutor<BizCustomer> {

    Optional<BizCustomer> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    List<BizCustomer> findByTenantIdOrderByIdAsc(Long tenantId);
}
