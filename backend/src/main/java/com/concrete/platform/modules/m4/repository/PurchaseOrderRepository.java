package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long>,
        JpaSpecificationExecutor<PurchaseOrder> {
    Optional<PurchaseOrder> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndOrderNo(Long tenantId, String orderNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);
}
