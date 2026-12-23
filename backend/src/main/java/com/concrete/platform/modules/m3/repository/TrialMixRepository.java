package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.TrialMix;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface TrialMixRepository extends JpaRepository<TrialMix, Long>, JpaSpecificationExecutor<TrialMix> {

    Optional<TrialMix> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndTrialNo(Long tenantId, String trialNo);
}
