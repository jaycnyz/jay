package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface MaterialBatchRepository extends JpaRepository<MaterialBatch, Long>,
        JpaSpecificationExecutor<MaterialBatch> {
    Optional<MaterialBatch> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndBatchNo(Long tenantId, String batchNo);
    boolean existsByWeighRecordId(Long weighRecordId);
}
