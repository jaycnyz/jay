package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.InspectionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface InspectionItemRepository extends JpaRepository<InspectionItem, Long>,
        JpaSpecificationExecutor<InspectionItem> {
    Optional<InspectionItem> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndSiteIdAndItemName(Long tenantId, Long siteId, String itemName);
    boolean existsByTenantIdAndSiteIdAndItemNameAndIdNot(Long tenantId, Long siteId, String itemName, Long id);
    List<InspectionItem> findByTenantIdAndSiteIdOrderBySortOrderAscIdAsc(Long tenantId, Long siteId);
}
