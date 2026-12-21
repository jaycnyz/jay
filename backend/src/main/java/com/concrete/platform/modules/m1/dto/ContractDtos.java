package com.concrete.platform.modules.m1.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ContractDtos {

    private ContractDtos() {
    }

    public record PriceItemRequest(
            @NotBlank(message = "强度等级不能为空")
            @Size(max = 64, message = "强度等级长度不能超过 64 位")
            String strengthGrade,
            @NotNull(message = "单价不能为空")
            @DecimalMin(value = "0", message = "单价不能为负数")
            BigDecimal unitPrice,
            @Size(max = 255, message = "备注长度不能超过 255 位")
            String remark
    ) {
    }

    public record PriceItemVo(Long id, String strengthGrade, BigDecimal unitPrice, String remark) {
    }

    public record PriceVersionVo(
            Long id,
            Integer versionNo,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String status,
            String changeType,
            Long adjustmentId,
            String remark,
            Instant createdAt,
            List<PriceItemVo> items
    ) {
    }

    public record AdjustmentVo(
            Long id,
            String adjustmentNo,
            LocalDate effectiveDate,
            String reason,
            String remark,
            Instant createdAt
    ) {
    }

    public record ContractVo(
            Long id,
            Long siteId,
            Long customerId,
            String customerName,
            String contractNo,
            String name,
            BigDecimal totalVolume,
            String settlementMethod,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record ContractDetailVo(
            ContractVo contract,
            List<PriceVersionVo> priceVersions,
            List<AdjustmentVo> adjustments
    ) {
    }

    public record ContractSaveRequest(
            @NotNull(message = "客户不能为空")
            Long customerId,
            @NotBlank(message = "合同编号不能为空")
            @Size(max = 64, message = "合同编号长度不能超过 64 位")
            String contractNo,
            @NotBlank(message = "合同名称不能为空")
            @Size(max = 128, message = "合同名称长度不能超过 128 位")
            String name,
            @NotNull(message = "合同方量不能为空")
            @DecimalMin(value = "0.01", message = "合同方量必须大于 0")
            BigDecimal totalVolume,
            @Size(max = 64, message = "结算方式长度不能超过 64 位")
            String settlementMethod,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @NotEmpty(message = "至少需要一条强度等级单价")
            @Valid
            List<PriceItemRequest> initialPrices
    ) {
    }

    public record ContractUpdateRequest(
            @NotBlank(message = "合同名称不能为空")
            @Size(max = 128, message = "合同名称长度不能超过 128 位")
            String name,
            @NotNull(message = "合同方量不能为空")
            @DecimalMin(value = "0.01", message = "合同方量必须大于 0")
            BigDecimal totalVolume,
            @Size(max = 64, message = "结算方式长度不能超过 64 位")
            String settlementMethod,
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record PriceAdjustmentRequest(
            @Size(max = 64, message = "调价单号长度不能超过 64 位")
            String adjustmentNo,
            @NotNull(message = "调价生效日期不能为空")
            LocalDate effectiveDate,
            @Size(max = 500, message = "调价原因长度不能超过 500 位")
            String reason,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @NotEmpty(message = "至少需要一条调价明细")
            @Valid
            List<PriceItemRequest> items
    ) {
    }
}
