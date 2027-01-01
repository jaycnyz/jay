package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.PurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long>,
        JpaSpecificationExecutor<PurchaseOrder> {
    Optional<PurchaseOrder> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndOrderNo(Long tenantId, String orderNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);

    /**
     * 仅查询采购订单的材料与站点（标量投影，不加载订单实体），用于创建到货预约前按 材料 -> 订单 顺序加锁。
     */
    @Query("select o.materialId as materialId, o.siteId as siteId from PurchaseOrder o "
            + "where o.id = :id and o.tenantId = :tenantId")
    Optional<OrderMaterialRef> findMaterialRefByIdAndTenantId(@Param("id") Long id, @Param("tenantId") Long tenantId);

    interface OrderMaterialRef {
        Long getMaterialId();

        Long getSiteId();
    }

    /**
     * 悲观写锁查询采购订单：确认/取消/完成/预约/过磅等状态流转串行化，避免并发状态覆盖。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PurchaseOrder o where o.id = :id and o.tenantId = :tenantId")
    Optional<PurchaseOrder> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}
