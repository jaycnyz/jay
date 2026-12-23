package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface MixRecipeRepository extends JpaRepository<MixRecipe, Long>, JpaSpecificationExecutor<MixRecipe> {

    Optional<MixRecipe> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndCode(Long tenantId, String code);

    boolean existsByTenantIdAndCodeAndIdNot(Long tenantId, String code, Long id);

    List<MixRecipe> findByTenantIdOrderByIdAsc(Long tenantId);
}
