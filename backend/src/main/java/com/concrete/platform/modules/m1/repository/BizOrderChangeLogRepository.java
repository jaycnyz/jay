package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizOrderChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BizOrderChangeLogRepository extends JpaRepository<BizOrderChangeLog, Long> {

    List<BizOrderChangeLog> findByOrderIdOrderByCreatedAtDescIdDesc(Long orderId);
}
