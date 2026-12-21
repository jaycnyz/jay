package com.concrete.platform.modules.m1.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderVo(
            Long id,
            Long siteId,
            String orderNo,
            Long customerId,
            String customerName,
            Long constructionSiteId,
            String constructionSiteName,
            Long contractId,
            String contractNo,
            String strengthGrade,
            BigDecimal volume,
            Instant pouringTime,
            String slump,
            String pumpMethod,
            String specialRequirements,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record OrderSaveRequest(
            @Size(max = 64, message = "订单编号长度不能超过 64 位")
            String orderNo,
            @NotNull(message = "客户不能为空")
            Long customerId,
            @NotNull(message = "工地不能为空")
            Long constructionSiteId,
            Long contractId,
            @NotBlank(message = "强度等级不能为空")
            @Size(max = 64, message = "强度等级长度不能超过 64 位")
            String strengthGrade,
            @NotNull(message = "方量不能为空")
            @DecimalMin(value = "0.01", message = "方量必须大于 0")
            BigDecimal volume,
            @NotNull(message = "浇筑时间不能为空")
            Instant pouringTime,
            @Size(max = 64, message = "坍落度长度不能超过 64 位")
            String slump,
            @Size(max = 64, message = "泵送方式长度不能超过 64 位")
            String pumpMethod,
            @Size(max = 1000, message = "特殊要求长度不能超过 1000 位")
            String specialRequirements,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record OrderChangeRequest(
            @NotBlank(message = "变更类型不能为空")
            String changeType,
            @DecimalMin(value = "0.01", message = "方量必须大于 0")
            BigDecimal volume,
            Instant pouringTime,
            @Size(max = 500, message = "变更原因长度不能超过 500 位")
            String reason
    ) {
    }

    public record OrderVoidRequest(
            @Size(max = 500, message = "作废原因长度不能超过 500 位")
            String reason
    ) {
    }

    public record OrderChangeLogVo(
            Long id,
            Long orderId,
            String changeType,
            String fieldName,
            String oldValue,
            String newValue,
            String reason,
            Long operatorId,
            String operatorName,
            Instant createdAt
    ) {
    }

    public record StatusSummary(String status, long count, BigDecimal totalVolume) {
    }

    public record SiteSummary(Long constructionSiteId, String constructionSiteName, long count, BigDecimal totalVolume) {
    }

    public record DateSummary(LocalDate date, long count, BigDecimal totalVolume) {
    }

    public record OrderDashboardVo(
            long totalCount,
            BigDecimal totalVolume,
            List<StatusSummary> statusSummary,
            List<SiteSummary> siteSummary,
            List<DateSummary> dateSummary
    ) {
    }
}
