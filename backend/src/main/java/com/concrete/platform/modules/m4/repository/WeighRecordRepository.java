package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.WeighRecord;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WeighRecordRepository extends JpaRepository<WeighRecord, Long>,
        JpaSpecificationExecutor<WeighRecord> {
    Optional<WeighRecord> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndBillNo(Long tenantId, String billNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);

    /**
     * 悲观写锁查询过磅单：检验创建批次时串行化，避免并发重复检验触发唯一约束冲突。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WeighRecord w where w.id = :id and w.tenantId = :tenantId")
    Optional<WeighRecord> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}
