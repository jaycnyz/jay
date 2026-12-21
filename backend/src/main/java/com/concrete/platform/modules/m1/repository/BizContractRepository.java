package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizContract;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface BizContractRepository extends JpaRepository<BizContract, Long>, JpaSpecificationExecutor<BizContract> {

    Optional<BizContract> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndContractNo(Long tenantId, String contractNo);

    boolean existsByTenantIdAndContractNoAndIdNot(Long tenantId, String contractNo, Long id);
}
