package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface BizOrderRepository extends JpaRepository<BizOrder, Long>, JpaSpecificationExecutor<BizOrder> {

    Optional<BizOrder> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndOrderNo(Long tenantId, String orderNo);
}
