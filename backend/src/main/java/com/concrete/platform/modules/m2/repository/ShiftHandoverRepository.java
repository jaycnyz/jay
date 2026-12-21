package com.concrete.platform.modules.m2.repository;

import com.concrete.platform.modules.m2.entity.ShiftHandover;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ShiftHandoverRepository extends JpaRepository<ShiftHandover, Long>,
        JpaSpecificationExecutor<ShiftHandover> {
}
