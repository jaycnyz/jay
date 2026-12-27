package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.MaterialIssue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface MaterialIssueRepository extends JpaRepository<MaterialIssue, Long>,
        JpaSpecificationExecutor<MaterialIssue> {
    Optional<MaterialIssue> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndIssueNo(Long tenantId, String issueNo);
    boolean existsByTenantIdAndTaskIdAndIssueType(Long tenantId, Long taskId, String issueType);
    boolean existsByTenantIdAndMaterialId(Long tenantId, Long materialId);
}
