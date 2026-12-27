package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface MaterialReturnRepository extends JpaRepository<MaterialReturn, Long>,
        JpaSpecificationExecutor<MaterialReturn> {
    boolean existsByTenantIdAndReturnNo(Long tenantId, String returnNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);

    /**
     * 统计批次累计已退数量，用于判断不合格批次是否已全部退货。
     */
    @Query("select coalesce(sum(r.quantity), 0) from MaterialReturn r "
            + "where r.tenantId = :tenantId and r.batchId = :batchId")
    BigDecimal sumQuantityByBatch(@Param("tenantId") Long tenantId, @Param("batchId") Long batchId);

    /**
     * 批量统计多个批次的累计已退数量，避免批次列表 N+1 查询。
     */
    @Query("select r.batchId as batchId, coalesce(sum(r.quantity), 0) as quantity from MaterialReturn r "
            + "where r.tenantId = :tenantId and r.batchId in :batchIds group by r.batchId")
    List<BatchReturnSum> sumQuantityByBatchIds(@Param("tenantId") Long tenantId,
                                               @Param("batchIds") Collection<Long> batchIds);

    interface BatchReturnSum {
        Long getBatchId();

        BigDecimal getQuantity();
    }
}
