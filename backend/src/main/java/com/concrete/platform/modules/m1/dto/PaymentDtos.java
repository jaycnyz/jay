package com.concrete.platform.modules.m1.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record PaymentVo(
            Long id,
            Long siteId,
            Long customerId,
            String customerName,
            Long contractId,
            String contractNo,
            Long orderId,
            String orderNo,
            BigDecimal amount,
            LocalDate paymentDate,
            String paymentMethod,
            String referenceNo,
            String remark,
            Instant createdAt
    ) {
    }

    public record PaymentSaveRequest(
            @NotNull(message = "客户不能为空")
            Long customerId,
            Long contractId,
            Long orderId,
            @NotNull(message = "回款金额不能为空")
            @DecimalMin(value = "0.01", message = "回款金额必须大于 0")
            BigDecimal amount,
            @NotNull(message = "回款日期不能为空")
            LocalDate paymentDate,
            @Size(max = 32, message = "回款方式长度不能超过 32 位")
            String paymentMethod,
            @Size(max = 64, message = "凭证号长度不能超过 64 位")
            String referenceNo,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }
}
