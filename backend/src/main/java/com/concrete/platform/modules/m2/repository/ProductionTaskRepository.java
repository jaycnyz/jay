package com.concrete.platform.modules.m2.repository;

import com.concrete.platform.modules.m2.entity.ProductionTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductionTaskRepository extends JpaRepository<ProductionTask, Long>,
        JpaSpecificationExecutor<ProductionTask> {

    Optional<ProductionTask> findByIdAndTenantId(Long id, Long tenantId);

    /**
     * 悲观写锁查询任务单：M4 倒冲时锁定任务行，避免同一任务被并发重复倒冲。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ProductionTask t where t.id = :id and t.tenantId = :tenantId")
    Optional<ProductionTask> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndTaskNo(Long tenantId, String taskNo);

    boolean existsByTenantIdAndOrderIdAndStatusNot(Long tenantId, Long orderId, String status);

    List<ProductionTask> findByTenantIdAndPlanDateBetweenAndStatusNot(Long tenantId, LocalDate startDate,
                                                                       LocalDate endDate, String status);

    List<ProductionTask> findByTenantIdAndLineIdAndPlanDateAndStatusNot(Long tenantId, Long lineId,
                                                                        LocalDate planDate, String status);

    List<ProductionTask> findByTenantIdAndLineIdInAndPlanDateBetweenAndStatusNot(Long tenantId,
                                                                                 Collection<Long> lineIds,
                                                                                 LocalDate startDate,
                                                                                 LocalDate endDate,
                                                                                 String status);
}
