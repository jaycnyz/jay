package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysDictItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SysDictItemRepository extends JpaRepository<SysDictItem, Long> {

    List<SysDictItem> findByDictTypeIdOrderBySortOrderAscIdAsc(Long dictTypeId);

    List<SysDictItem> findByDictTypeIdAndStatusOrderBySortOrderAscIdAsc(Long dictTypeId, String status);

    Optional<SysDictItem> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByDictTypeIdAndValue(Long dictTypeId, String value);

    boolean existsByDictTypeIdAndValueAndIdNot(Long dictTypeId, String value, Long id);
}
