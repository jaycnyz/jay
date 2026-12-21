package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizContractPriceVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BizContractPriceVersionRepository extends JpaRepository<BizContractPriceVersion, Long> {

    List<BizContractPriceVersion> findByContractIdOrderByVersionNoDesc(Long contractId);

    Optional<BizContractPriceVersion> findFirstByContractIdOrderByVersionNoDesc(Long contractId);

    Optional<BizContractPriceVersion> findFirstByContractIdAndStatusOrderByVersionNoDesc(Long contractId, String status);

    Optional<BizContractPriceVersion> findByIdAndTenantId(Long id, Long tenantId);
}
