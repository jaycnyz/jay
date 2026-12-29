package com.concrete.platform.modules.m3.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class MaterialPriceDtos {

    private MaterialPriceDtos() {
    }

    public record PriceSaveRequest(
            Long siteId,
            @NotBlank(message = "材料名称不能为空")
            @Size(max = 128, message = "材料名称长度不能超过 128 位")
            String materialName,
            @Size(max = 64, message = "材料编码长度不能超过 64 位")
            String materialCode,
            @Size(max = 32, message = "材料类型长度不能超过 32 位")
            String materialType,
            @NotNull(message = "参考单价不能为空")
            @DecimalMin(value = "0", message = "参考单价不能为负数")
            @Digits(integer = 12, fraction = 2, message = "参考单价最多 12 位整数、2 位小数")
            BigDecimal unitPrice,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record PriceVo(
            Long id,
            Long siteId,
            String materialName,
            String materialCode,
            String materialType,
            BigDecimal unitPrice,
            String status,
            String remark,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record PriceOption(
            Long id,
            String materialName,
            String materialType,
            BigDecimal unitPrice
    ) {
    }
}
