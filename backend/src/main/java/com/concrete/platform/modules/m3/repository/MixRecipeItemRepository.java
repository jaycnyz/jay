package com.concrete.platform.modules.m3.repository;

import com.concrete.platform.modules.m3.entity.MixRecipeItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface MixRecipeItemRepository extends JpaRepository<MixRecipeItem, Long> {

    List<MixRecipeItem> findByVersionIdOrderBySortOrderAscIdAsc(Long versionId);

    List<MixRecipeItem> findByVersionIdInOrderByVersionIdAscSortOrderAscIdAsc(Collection<Long> versionIds);
}
