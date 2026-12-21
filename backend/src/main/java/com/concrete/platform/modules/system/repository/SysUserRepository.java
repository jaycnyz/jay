package com.concrete.platform.modules.system.repository;

import com.concrete.platform.modules.system.entity.SysUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface SysUserRepository extends JpaRepository<SysUser, Long>, JpaSpecificationExecutor<SysUser> {

    Optional<SysUser> findByTenantIdAndUsername(Long tenantId, String username);

    Optional<SysUser> findByIdAndTenantId(Long id, Long tenantId);

    boolean existsByTenantIdAndUsername(Long tenantId, String username);

    boolean existsByTenantIdAndUsernameAndIdNot(Long tenantId, String username, Long id);

    long countByOrgId(Long orgId);

    long countBySiteId(Long siteId);

    /**
     * 组织迁移到其他站点后，同步该组织子树下用户的所属站点。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update SysUser u set u.siteId = :siteId, u.updatedBy = :operatorId where u.orgId in :orgIds")
    int updateSiteIdByOrgIds(@Param("orgIds") Collection<Long> orgIds,
                             @Param("siteId") Long siteId,
                             @Param("operatorId") Long operatorId);
}
