package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.Stocktake;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StocktakeRepository extends JpaRepository<Stocktake, Long>, JpaSpecificationExecutor<Stocktake> {
    boolean existsByTenantIdAndStocktakeNo(Long tenantId, String stocktakeNo);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);
}
