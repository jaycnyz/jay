package com.concrete.platform.modules.m4.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record StockSummaryVo(
            Long materialId,
            String materialName,
            String materialCode,
            String materialType,
            String unit,
            BigDecimal totalQuantity,
            BigDecimal safetyStock,
            boolean belowSafety,
            int batchCount
    ) {
    }

    public record BatchStockVo(
            Long batchId,
            String batchNo,
            Long materialId,
            String materialName,
            String unit,
            BigDecimal quantity,
            Instant inboundTime
    ) {
    }

    public record LedgerVo(
            Long id,
            Long siteId,
            Long materialId,
            String materialName,
            String unit,
            Long batchId,
            String batchNo,
            String bizType,
            String direction,
            BigDecimal quantity,
            String referenceType,
            Long referenceId,
            String referenceNo,
            Instant occurredAt,
            String remark,
            Instant createdAt
    ) {
    }

    public record IssueCreateRequest(
            @NotNull(message = "材料不能为空")
            Long materialId,
            Long batchId,
            @NotNull(message = "领用数量不能为空")
            @DecimalMin(value = "0.001", message = "领用数量必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "领用数量最多 11 位整数、3 位小数")
            BigDecimal quantity,
            Instant occurredAt,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record IssueVo(
            Long id,
            Long siteId,
            String issueNo,
            String issueType,
            Long taskId,
            Long recipeVersionId,
            Long materialId,
            String materialName,
            String unit,
            Long batchId,
            BigDecimal quantity,
            BigDecimal theoreticalQuantity,
            BigDecimal diffQuantity,
            Instant occurredAt,
            String remark,
            Instant createdAt
    ) {
    }

    public record ActualOverride(
            @NotBlank(message = "材料名称不能为空")
            String materialName,
            @NotNull(message = "实际用量不能为空")
            @DecimalMin(value = "0", message = "实际用量不能为负数")
            @Digits(integer = 11, fraction = 3, message = "实际用量最多 11 位整数、3 位小数")
            BigDecimal actualQuantity
    ) {
    }

    public record BackflushRequest(
            @NotNull(message = "任务单不能为空")
            Long taskId,
            @Valid
            List<ActualOverride> overrides,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record BackflushResultVo(
            Long taskId,
            String taskNo,
            Long recipeVersionId,
            Integer recipeVersionNo,
            String recipeName,
            BigDecimal taskVolume,
            List<IssueVo> issues
    ) {
    }

    public record BackflushTaskOption(
            Long id,
            String taskNo,
            String orderNo,
            String strengthGrade,
            BigDecimal volume,
            String status,
            Long recipeVersionId,
            Integer recipeVersionNo,
            String recipeVersionStatus,
            boolean bound
    ) {
    }

    public record StocktakeCreateRequest(
            @NotNull(message = "批次不能为空")
            Long batchId,
            @NotNull(message = "实盘数量不能为空")
            @DecimalMin(value = "0", message = "实盘数量不能为负数")
            @Digits(integer = 11, fraction = 3, message = "实盘数量最多 11 位整数、3 位小数")
            BigDecimal countedQuantity,
            @NotNull(message = "盘点日期不能为空")
            LocalDate stocktakeDate,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record StocktakeVo(
            Long id,
            Long siteId,
            String stocktakeNo,
            Long batchId,
            String batchNo,
            Long materialId,
            String materialName,
            String unit,
            BigDecimal bookQuantity,
            BigDecimal countedQuantity,
            BigDecimal diffQuantity,
            String result,
            LocalDate stocktakeDate,
            String remark,
            Instant createdAt
    ) {
    }

    public record LossCreateRequest(
            @NotNull(message = "批次不能为空")
            Long batchId,
            @NotNull(message = "损耗数量不能为空")
            @DecimalMin(value = "0.001", message = "损耗数量必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "损耗数量最多 11 位整数、3 位小数")
            BigDecimal quantity,
            Instant occurredAt,
            @Size(max = 500, message = "损耗原因长度不能超过 500 位")
            String reason
    ) {
    }

    public record ReturnCreateRequest(
            @NotNull(message = "批次不能为空")
            Long batchId,
            @DecimalMin(value = "0.001", message = "退货数量必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "退货数量最多 11 位整数、3 位小数")
            BigDecimal quantity,
            @Size(max = 500, message = "退货原因长度不能超过 500 位")
            String reason,
            Instant returnTime,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record ReturnVo(
            Long id,
            Long siteId,
            String returnNo,
            Long batchId,
            String batchNo,
            Long materialId,
            String materialName,
            String unit,
            Long supplierId,
            String supplierName,
            BigDecimal quantity,
            String reason,
            Instant returnTime,
            String remark,
            Instant createdAt
    ) {
    }
}
