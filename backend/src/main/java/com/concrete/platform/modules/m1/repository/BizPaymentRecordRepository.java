package com.concrete.platform.modules.m1.repository;

import com.concrete.platform.modules.m1.entity.BizPaymentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BizPaymentRecordRepository extends JpaRepository<BizPaymentRecord, Long>,
        JpaSpecificationExecutor<BizPaymentRecord> {
}
