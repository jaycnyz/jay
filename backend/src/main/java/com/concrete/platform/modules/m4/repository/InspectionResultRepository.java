package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.InspectionResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface InspectionResultRepository extends JpaRepository<InspectionResult, Long> {
    List<InspectionResult> findByInspectionIdOrderBySortOrderAscIdAsc(Long inspectionId);
    List<InspectionResult> findByInspectionIdInOrderByInspectionIdAscSortOrderAscIdAsc(Collection<Long> inspectionIds);
}
