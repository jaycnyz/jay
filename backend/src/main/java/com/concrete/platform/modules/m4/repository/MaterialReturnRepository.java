package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface MaterialReturnRepository extends JpaRepository<MaterialReturn, Long>,
        JpaSpecificationExecutor<MaterialReturn> {
    boolean existsByTenantIdAndReturnNo(Long tenantId, String returnNo);
}
