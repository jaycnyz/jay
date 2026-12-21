package com.concrete.platform.modules.m2.repository;

import com.concrete.platform.modules.m2.entity.ProductionLineSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ProductionLineSlotRepository extends JpaRepository<ProductionLineSlot, Long> {

    List<ProductionLineSlot> findByLineIdOrderByStartTimeAsc(Long lineId);

    List<ProductionLineSlot> findByLineIdInOrderByLineIdAscStartTimeAsc(Collection<Long> lineIds);

    void deleteByLineId(Long lineId);
}
