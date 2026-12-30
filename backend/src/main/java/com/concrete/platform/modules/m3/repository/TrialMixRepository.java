package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.TrialMix;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TrialMixRepository extends JpaRepository<TrialMix, Long>, JpaSpecificationExecutor<TrialMix> {

    Optional<TrialMix> findByIdAndTenantId(Long id, Long tenantId);

    /**
     * 悲观写锁查询试配记录：结论录入串行化，避免并发重复提交或覆盖。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TrialMix t where t.id = :id and t.tenantId = :tenantId")
    Optional<TrialMix> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndTrialNo(Long tenantId, String trialNo);
}
