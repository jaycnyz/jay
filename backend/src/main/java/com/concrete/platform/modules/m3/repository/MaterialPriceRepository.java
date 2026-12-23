package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MaterialPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface MaterialPriceRepository extends JpaRepository<MaterialPrice, Long>,
        JpaSpecificationExecutor<MaterialPrice> {

    Optional<MaterialPrice> findByIdAndTenantId(Long id, Long tenantId);

    List<MaterialPrice> findByTenantIdAndSiteIdOrderByMaterialNameAsc(Long tenantId, Long siteId);

    Optional<MaterialPrice> findByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);

    boolean existsByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);

    boolean existsByTenantIdAndSiteIdAndMaterialNameAndIdNot(Long tenantId, Long siteId, String materialName, Long id);
}
