package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.InventoryStock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryStockRepository extends JpaRepository<InventoryStock, Long> {
    List<InventoryStock> findByTenantIdAndSiteIdAndMaterialIdOrderByBatchIdAsc(Long tenantId, Long siteId,
                                                                              Long materialId);
    List<InventoryStock> findByTenantIdAndBatchIdIn(Long tenantId, Collection<Long> batchIds);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);

    /**
     * 悲观写锁查询批次库存：用于出库/入库/盘点/退货等库存变更，防止并发超扣与覆盖。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStock s where s.tenantId = :tenantId and s.siteId = :siteId "
            + "and s.materialId = :materialId and s.batchId = :batchId")
    Optional<InventoryStock> findForUpdate(@Param("tenantId") Long tenantId, @Param("siteId") Long siteId,
                                           @Param("materialId") Long materialId, @Param("batchId") Long batchId);

    /**
     * 悲观写锁查询某材料全部批次库存，按 batchId 升序加锁，保证 FIFO 扣减与并发操作串行化。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStock s where s.tenantId = :tenantId and s.siteId = :siteId "
            + "and s.materialId = :materialId order by s.batchId asc")
    List<InventoryStock> findByMaterialForUpdate(@Param("tenantId") Long tenantId, @Param("siteId") Long siteId,
                                                 @Param("materialId") Long materialId);

    /**
     * 悲观写锁查询批次库存（盘点/退货使用），按租户与站点过滤，与其它锁查询口径一致。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryStock s where s.tenantId = :tenantId and s.siteId = :siteId "
            + "and s.batchId = :batchId")
    Optional<InventoryStock> findByBatchIdForUpdate(@Param("tenantId") Long tenantId, @Param("siteId") Long siteId,
                                                    @Param("batchId") Long batchId);
}
