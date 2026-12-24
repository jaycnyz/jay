package com.concrete.platform.modules.m4.repository;

import com.concrete.platform.modules.m4.entity.ArrivalAppointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ArrivalAppointmentRepository extends JpaRepository<ArrivalAppointment, Long>,
        JpaSpecificationExecutor<ArrivalAppointment> {
    Optional<ArrivalAppointment> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndAppointmentNo(Long tenantId, String appointmentNo);
}
