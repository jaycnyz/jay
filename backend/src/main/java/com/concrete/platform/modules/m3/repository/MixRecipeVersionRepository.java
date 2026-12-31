package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MixRecipeVersionRepository extends JpaRepository<MixRecipeVersion, Long> {

    Optional<MixRecipeVersion> findByIdAndTenantId(Long id, Long tenantId);

    /**
     * 仅查询版本所属配方 ID（标量投影，不加载版本实体），用于先锁配方聚合根再锁版本行。
     */
    @Query("select v.recipeId from MixRecipeVersion v where v.id = :id and v.tenantId = :tenantId")
    Optional<Long> findRecipeIdByIdAndTenantId(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 悲观写锁查询配方版本：版本编辑/提交/审批/驳回/失效串行化，避免覆盖数据或绕过状态机。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from MixRecipeVersion v where v.id = :id and v.tenantId = :tenantId")
    Optional<MixRecipeVersion> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    List<MixRecipeVersion> findByRecipeIdOrderByVersionNoDesc(Long recipeId);

    List<MixRecipeVersion> findByRecipeIdInOrderByRecipeIdAscVersionNoDesc(Collection<Long> recipeIds);

    List<MixRecipeVersion> findByTenantIdOrderByRecipeIdAscVersionNoDesc(Long tenantId);

    Optional<MixRecipeVersion> findFirstByRecipeIdOrderByVersionNoDesc(Long recipeId);
}
