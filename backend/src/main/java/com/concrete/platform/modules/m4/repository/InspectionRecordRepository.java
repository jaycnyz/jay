package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.InspectionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface InspectionRecordRepository extends JpaRepository<InspectionRecord, Long>,
        JpaSpecificationExecutor<InspectionRecord> {
    Optional<InspectionRecord> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByWeighRecordId(Long weighRecordId);
}
