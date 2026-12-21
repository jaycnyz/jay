package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizContractPriceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BizContractPriceItemRepository extends JpaRepository<BizContractPriceItem, Long> {

    List<BizContractPriceItem> findByVersionIdOrderByIdAsc(Long versionId);

    List<BizContractPriceItem> findByVersionIdInOrderByVersionIdAscIdAsc(Collection<Long> versionIds);

    void deleteByVersionId(Long versionId);
}
