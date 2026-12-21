package com.concrete.platform.modules.m2.repository;

import com.concrete.platform.modules.m2.entity.ProductionTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductionTaskRepository extends JpaRepository<ProductionTask, Long>,
        JpaSpecificationExecutor<ProductionTask> {

    Optional<ProductionTask> findByIdAndTenantId(Long id, Long tenantId);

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
