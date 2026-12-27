package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.WeighRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface WeighRecordRepository extends JpaRepository<WeighRecord, Long>,
        JpaSpecificationExecutor<WeighRecord> {
    Optional<WeighRecord> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndBillNo(Long tenantId, String billNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);
}
