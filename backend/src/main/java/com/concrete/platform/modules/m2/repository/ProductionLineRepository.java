package com.concrete.platform.modules.m2.repository;

import com.concrete.platform.modules.m2.entity.ProductionLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface ProductionLineRepository extends JpaRepository<ProductionLine, Long>,
        JpaSpecificationExecutor<ProductionLine> {

    Optional<ProductionLine> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    List<ProductionLine> findByTenantIdOrderByIdAsc(Long tenantId);
}
