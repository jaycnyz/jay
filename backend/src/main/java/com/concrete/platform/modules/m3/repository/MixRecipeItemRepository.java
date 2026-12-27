package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface MixRecipeItemRepository extends JpaRepository<MixRecipeItem, Long> {

    List<MixRecipeItem> findByVersionIdOrderBySortOrderAscIdAsc(Long versionId);

    List<MixRecipeItem> findByVersionIdInOrderByVersionIdAscSortOrderAscIdAsc(Collection<Long> versionIds);

    /**
     * 统计某站点配方明细中引用指定材料名称的数量（用于 M4 材料改名引用一致性校验）。
     */
    @Query("select count(i) from MixRecipeItem i, MixRecipeVersion v, MixRecipe r "
            + "where i.versionId = v.id and v.recipeId = r.id "
            + "and r.tenantId = :tenantId and r.siteId = :siteId and i.materialName = :materialName")
    long countBySiteAndMaterialName(@Param("tenantId") Long tenantId, @Param("siteId") Long siteId,
                                    @Param("materialName") String materialName);
}
