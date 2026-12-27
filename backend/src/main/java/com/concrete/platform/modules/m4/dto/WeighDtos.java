package com.concrete.platform.modules.m4.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class WeighDtos {

    private WeighDtos() {
    }

    public record InspectionItemSaveRequest(
            Long siteId,
            @NotBlank(message = "快检项目名称不能为空")
            @Size(max = 128, message = "快检项目名称长度不能超过 128 位")
            String itemName,
            @Size(max = 64, message = "快检项目编码长度不能超过 64 位")
            String itemCode,
            @Size(max = 32, message = "材料类别长度不能超过 32 位")
            String materialType,
            @Size(max = 32, message = "单位长度不能超过 32 位")
            String unit,
            Integer sortOrder,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record InspectionItemVo(
            Long id,
            Long siteId,
            String itemName,
            String itemCode,
            String materialType,
            String unit,
            Integer sortOrder,
            String status,
            String remark
    ) {
    }

    public record WeighCreateRequest(
            @NotBlank(message = "车号不能为空")
            @Size(max = 32, message = "车号长度不能超过 32 位")
            String vehicleNo,
            @NotNull(message = "材料不能为空")
            Long materialId,
            @NotNull(message = "供应商不能为空")
            Long supplierId,
            Long purchaseOrderId,
            Long appointmentId,
            @NotNull(message = "毛重不能为空")
            @DecimalMin(value = "0.001", message = "毛重必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "毛重最多 11 位整数、3 位小数")
            BigDecimal grossWeight,
            @NotNull(message = "皮重不能为空")
            @DecimalMin(value = "0", message = "皮重不能为负数")
            @Digits(integer = 11, fraction = 3, message = "皮重最多 11 位整数、3 位小数")
            BigDecimal tareWeight,
            @NotNull(message = "净重不能为空")
            @DecimalMin(value = "0.001", message = "净重必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "净重最多 11 位整数、3 位小数")
            BigDecimal netWeight,
            @NotNull(message = "过磅时间不能为空")
            Instant weighedAt,
            @Size(max = 500, message = "磅单照片地址长度不能超过 500 位")
            String photoUrl,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record WeighVo(
            Long id,
            Long siteId,
            String billNo,
            String vehicleNo,
            Long materialId,
            String materialName,
            String materialUnit,
            Long supplierId,
            String supplierName,
            Long purchaseOrderId,
            String orderNo,
            Long appointmentId,
            BigDecimal grossWeight,
            BigDecimal tareWeight,
            BigDecimal netWeight,
            Instant weighedAt,
            String photoUrl,
            String source,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record InspectionResultRequest(
            @NotNull(message = "快检项目不能为空")
            Long itemId,
            @NotBlank(message = "快检结果不能为空")
            @Size(max = 128, message = "快检结果长度不能超过 128 位")
            String resultValue,
            @NotNull(message = "是否合格不能为空")
            Boolean qualified
    ) {
    }

    public record InspectionCreateRequest(
            @NotNull(message = "过磅单不能为空")
            Long weighRecordId,
            @DecimalMin(value = "0", message = "含水率不能为负数")
            @DecimalMax(value = "100", message = "含水率不能超过 100%")
            @Digits(integer = 5, fraction = 3, message = "含水率最多 5 位整数、3 位小数")
            BigDecimal moistureContent,
            Instant inspectedAt,
            @NotBlank(message = "检验结论不能为空")
            String conclusion,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @NotEmpty(message = "至少录入一条快检结果")
            @Valid
            List<InspectionResultRequest> items
    ) {
    }

    public record InspectionResultVo(
            Long id,
            Long itemId,
            String itemName,
            String itemCode,
            String unit,
            String resultValue,
            Boolean qualified,
            Integer sortOrder
    ) {
    }

    public record InspectionVo(
            Long id,
            Long siteId,
            Long batchId,
            String batchNo,
            Long weighRecordId,
            Long materialId,
            String materialName,
            Long supplierId,
            String supplierName,
            Instant inspectedAt,
            String conclusion,
            BigDecimal moistureContent,
            String remark,
            Instant createdAt,
            List<InspectionResultVo> items
    ) {
    }

    public record BatchVo(
            Long id,
            Long siteId,
            String batchNo,
            Long materialId,
            String materialName,
            String materialUnit,
            Long supplierId,
            String supplierName,
            Long weighRecordId,
            Long purchaseOrderId,
            BigDecimal netWeight,
            BigDecimal moistureContent,
            String inspectionConclusion,
            Long inspectionId,
            String status,
            Instant inboundTime,
            String remark,
            Instant createdAt,
            BigDecimal stockQuantity,
            BigDecimal returnedQuantity
    ) {
    }
}
