package com.concrete.platform.modules.m3.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class ConversionDtos {

    private ConversionDtos() {
    }

    public record MoistureOverride(
            @NotBlank(message = "材料名称不能为空")
            String materialName,
            @NotNull(message = "含水率不能为空")
            @DecimalMin(value = "0", message = "含水率不能为负数")
            @DecimalMax(value = "100", message = "含水率不能超过 100%")
            BigDecimal moistureContent
    ) {
    }

    public record ConversionRequest(
            @NotNull(message = "方量不能为空")
            @DecimalMin(value = "0.01", message = "方量必须大于 0")
            BigDecimal volume,
            @Valid
            List<MoistureOverride> moistureOverrides
    ) {
    }

    public record ConversionItemVo(
            String materialName,
            String materialType,
            BigDecimal theoreticalDosage,
            BigDecimal moistureContent,
            BigDecimal lossRate,
            BigDecimal constructionDosage,
            BigDecimal dosageWithLoss,
            BigDecimal totalDosage,
            BigDecimal unitPrice,
            BigDecimal costPerM3
    ) {
    }

    public record ConversionVo(
            Long versionId,
            Long recipeId,
            String recipeCode,
            String recipeName,
            Integer versionNo,
            String strengthGrade,
            BigDecimal volume,
            List<ConversionItemVo> items,
            BigDecimal totalCostPerM3,
            BigDecimal totalCost,
            List<String> missingPriceMaterials
    ) {
    }

    public record CostItemVo(
            String materialName,
            String materialType,
            BigDecimal dosageWithLossPerM3,
            BigDecimal unitPrice,
            BigDecimal costPerM3
    ) {
    }

    public record CostVo(
            Long versionId,
            Long recipeId,
            String recipeCode,
            String recipeName,
            Integer versionNo,
            String strengthGrade,
            BigDecimal totalCostPerM3,
            List<CostItemVo> items,
            List<String> missingPriceMaterials
    ) {
    }
}
