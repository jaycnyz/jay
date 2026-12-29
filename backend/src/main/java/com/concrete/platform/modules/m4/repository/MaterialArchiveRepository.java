package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialArchive;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MaterialArchiveRepository extends JpaRepository<MaterialArchive, Long>,
        JpaSpecificationExecutor<MaterialArchive> {
    Optional<MaterialArchive> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);
    boolean existsByTenantIdAndSiteIdAndMaterialNameAndIdNot(Long tenantId, Long siteId, String materialName, Long id);
    Optional<MaterialArchive> findByTenantIdAndSiteIdAndMaterialName(Long tenantId, Long siteId, String materialName);

    /**
     * 悲观写锁查询材料档案：改名/改单位校验与引用创建（采购、过磅、配方、材料单价）串行化，消除 TOCTOU 窗口。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MaterialArchive m where m.id = :id and m.tenantId = :tenantId")
    Optional<MaterialArchive> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 按站点+材料名称悲观写锁查询材料档案（M3 配方/材料单价写入前锁定已存在的材料档案）。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MaterialArchive m where m.tenantId = :tenantId and m.siteId = :siteId "
            + "and m.materialName = :materialName")
    Optional<MaterialArchive> findForUpdateByName(@Param("tenantId") Long tenantId, @Param("siteId") Long siteId,
                                                  @Param("materialName") String materialName);
}
