package com.concrete.platform.modules.m4.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class ArchiveDtos {

    private ArchiveDtos() {
    }

    public record SupplierSaveRequest(
            Long siteId,
            @NotBlank(message = "供应商编码不能为空")
            @Size(max = 64, message = "供应商编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "供应商名称不能为空")
            @Size(max = 128, message = "供应商名称长度不能超过 128 位")
            String name,
            @Size(max = 64, message = "联系人长度不能超过 64 位")
            String contactName,
            @Size(max = 32, message = "联系电话长度不能超过 32 位")
            String contactPhone,
            @Size(max = 255, message = "地址长度不能超过 255 位")
            String address,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record SupplierVo(
            Long id,
            Long siteId,
            String code,
            String name,
            String contactName,
            String contactPhone,
            String address,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record SupplierOption(Long id, String code, String name) {
    }

    public record MaterialSaveRequest(
            Long siteId,
            @NotBlank(message = "材料名称不能为空")
            @Size(max = 128, message = "材料名称长度不能超过 128 位")
            String materialName,
            @Size(max = 64, message = "材料编码长度不能超过 64 位")
            String materialCode,
            @Size(max = 16, message = "计量单位长度不能超过 16 位")
            String unit,
            @Size(max = 32, message = "材料类别长度不能超过 32 位")
            String materialType,
            @DecimalMin(value = "0", message = "安全库存不能为负数")
            @Digits(integer = 11, fraction = 3, message = "安全库存最多 11 位整数、3 位小数")
            BigDecimal safetyStock,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record MaterialVo(
            Long id,
            Long siteId,
            String materialName,
            String materialCode,
            String unit,
            String materialType,
            BigDecimal safetyStock,
            String status,
            String remark,
            Instant createdAt
    ) {
    }

    public record MaterialOption(
            Long id,
            String materialName,
            String materialCode,
            String unit,
            String materialType,
            BigDecimal safetyStock
    ) {
    }
}
