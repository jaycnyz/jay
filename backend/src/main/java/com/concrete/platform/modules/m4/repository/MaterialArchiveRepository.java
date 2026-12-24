package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialArchive;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface MaterialArchiveRepository extends JpaRepository<MaterialArchive, Long>,
        JpaSpecificationExecutor<MaterialArchive> {
    Optional<MaterialArchive> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);
    boolean existsByTenantIdAndSiteIdAndMaterialNameAndIdNot(Long tenantId, Long siteId, String materialName, Long id);
    List<MaterialArchive> findByTenantIdAndSiteIdOrderByIdAsc(Long tenantId, Long siteId);
    Optional<MaterialArchive> findByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);
}
