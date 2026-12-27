package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MaterialBatchRepository extends JpaRepository<MaterialBatch, Long>,
        JpaSpecificationExecutor<MaterialBatch> {
    Optional<MaterialBatch> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndBatchNo(Long tenantId, String batchNo);
    boolean existsByWeighRecordId(Long weighRecordId);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);

    /**
     * 悲观写锁查询批次：入库、盘点、损耗、退货等状态流转串行化，避免重复入库与并发退货超退。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from MaterialBatch b where b.id = :id and b.tenantId = :tenantId")
    Optional<MaterialBatch> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}
