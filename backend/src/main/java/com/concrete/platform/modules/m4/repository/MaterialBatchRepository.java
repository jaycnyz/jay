package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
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

    /**
     * 按批次 ID 升序锁定某材料全部批次：FIFO 出库/倒冲在扣减库存前先按 Batch -> Stock 顺序加锁，
     * 与退货/盘点/损耗/入库的批次锁顺序一致，避免库存流水外键隐式锁导致死锁。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from MaterialBatch b where b.tenantId = :tenantId and b.siteId = :siteId "
            + "and b.materialId = :materialId order by b.id asc")
    List<MaterialBatch> findByTenantIdAndSiteIdAndMaterialIdOrderByIdAscForUpdate(
            @Param("tenantId") Long tenantId, @Param("siteId") Long siteId, @Param("materialId") Long materialId);
}
