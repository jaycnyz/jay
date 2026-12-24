package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.InventoryStock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InventoryStockRepository extends JpaRepository<InventoryStock, Long> {
    Optional<InventoryStock> findByTenantIdAndSiteIdAndMaterialIdAndBatchId(Long tenantId, Long siteId,
                                                                             Long materialId, Long batchId);
    List<InventoryStock> findByTenantIdAndSiteIdAndMaterialIdOrderByBatchIdAsc(Long tenantId, Long siteId,
                                                                              Long materialId);
    List<InventoryStock> findByTenantIdAndSiteIdOrderByMaterialIdAscBatchIdAsc(Long tenantId, Long siteId);
    Optional<InventoryStock> findByBatchId(Long batchId);
}
