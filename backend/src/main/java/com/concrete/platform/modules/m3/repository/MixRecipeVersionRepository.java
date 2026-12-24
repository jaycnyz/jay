package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MixRecipeVersionRepository extends JpaRepository<MixRecipeVersion, Long> {

    Optional<MixRecipeVersion> findByIdAndTenantId(Long id, Long tenantId);

    List<MixRecipeVersion> findByRecipeIdOrderByVersionNoDesc(Long recipeId);

    List<MixRecipeVersion> findByRecipeIdInOrderByRecipeIdAscVersionNoDesc(Collection<Long> recipeIds);

    List<MixRecipeVersion> findByTenantIdOrderByRecipeIdAscVersionNoDesc(Long tenantId);

    Optional<MixRecipeVersion> findFirstByRecipeIdOrderByVersionNoDesc(Long recipeId);

    Optional<MixRecipeVersion> findFirstByRecipeIdAndStatusOrderByVersionNoDesc(Long recipeId, String status);
}
