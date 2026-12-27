package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.StockLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StockLedgerRepository extends JpaRepository<StockLedger, Long>,
        JpaSpecificationExecutor<StockLedger> {
    boolean existsByTenantIdAndReferenceNo(Long tenantId, String referenceNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);
}
