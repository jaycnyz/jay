package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipe;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MixRecipeRepository extends JpaRepository<MixRecipe, Long>, JpaSpecificationExecutor<MixRecipe> {

    Optional<MixRecipe> findByIdAndTenantId(Long id, Long tenantId);

    /**
     * 悲观写锁查询配方：审批/失效/新建版本按配方串行化，避免同配方多版本并发生效或版本号冲突。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MixRecipe r where r.id = :id and r.tenantId = :tenantId")
    Optional<MixRecipe> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    List<MixRecipe> findByTenantIdOrderByIdAsc(Long tenantId);
}
