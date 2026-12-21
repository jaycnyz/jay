package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizPriceAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BizPriceAdjustmentRepository extends JpaRepository<BizPriceAdjustment, Long> {

    List<BizPriceAdjustment> findByContractIdOrderByIdDesc(Long contractId);

    boolean existsByTenantIdAndAdjustmentNo(Long tenantId, String adjustmentNo);
}
