package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.ArrivalAppointment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArrivalAppointmentRepository extends JpaRepository<ArrivalAppointment, Long>,
        JpaSpecificationExecutor<ArrivalAppointment> {
    boolean existsByTenantIdAndAppointmentNo(Long tenantId, String appointmentNo);

    /**
     * 仅查询预约所属订单与站点（标量投影，不加载预约实体），用于按 材料 -> 订单 -> 预约 顺序加锁。
     */
    @Query("select a.purchaseOrderId as purchaseOrderId, a.siteId as siteId from ArrivalAppointment a "
            + "where a.id = :id and a.tenantId = :tenantId")
    Optional<AppointmentOrderRef> findOrderRefByIdAndTenantId(@Param("id") Long id, @Param("tenantId") Long tenantId);

    interface AppointmentOrderRef {
        Long getPurchaseOrderId();

        Long getSiteId();
    }

    /**
     * 悲观写锁查询到货预约：取消预约/过磅推进状态串行化，避免并发状态覆盖。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ArrivalAppointment a where a.id = :id and a.tenantId = :tenantId")
    Optional<ArrivalAppointment> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 悲观写锁查询采购订单下指定状态的预约（取消采购单联动取消预约使用），防止并发重复取消或状态覆盖。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ArrivalAppointment a where a.tenantId = :tenantId "
            + "and a.purchaseOrderId = :purchaseOrderId and a.status = :status order by a.id asc")
    List<ArrivalAppointment> findByTenantIdAndPurchaseOrderIdAndStatusForUpdate(
            @Param("tenantId") Long tenantId, @Param("purchaseOrderId") Long purchaseOrderId,
            @Param("status") String status);
}
