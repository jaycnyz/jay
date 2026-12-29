package com.concrete.platform.modules.m3.dto;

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

public final class RecipeDtos {

    private RecipeDtos() {
    }

    public record RecipeItemRequest(
            @NotBlank(message = "材料名称不能为空")
            @Size(max = 128, message = "材料名称长度不能超过 128 位")
            String materialName,
            @Size(max = 64, message = "材料编码长度不能超过 64 位")
            String materialCode,
            @Size(max = 32, message = "材料类型长度不能超过 32 位")
            String materialType,
            @NotNull(message = "理论用量不能为空")
            @DecimalMin(value = "0.001", message = "理论用量必须大于 0")
            @Digits(integer = 11, fraction = 3, message = "理论用量最多 11 位整数、3 位小数")
            BigDecimal theoreticalDosage,
            @DecimalMin(value = "0", message = "含水率不能为负数")
            @DecimalMax(value = "100", message = "含水率不能超过 100%")
            @Digits(integer = 5, fraction = 3, message = "含水率最多 5 位整数、3 位小数")
            BigDecimal moistureContent,
            @DecimalMin(value = "0", message = "损耗率不能为负数")
            @DecimalMax(value = "100", message = "损耗率不能超过 100%")
            @Digits(integer = 5, fraction = 3, message = "损耗率最多 5 位整数、3 位小数")
            BigDecimal lossRate,
            Integer sortOrder,
            @Size(max = 255, message = "备注长度不能超过 255 位")
            String remark
    ) {
    }

    public record RecipeItemVo(
            Long id,
            String materialName,
            String materialCode,
            String materialType,
            BigDecimal theoreticalDosage,
            BigDecimal moistureContent,
            BigDecimal lossRate,
            Integer sortOrder,
            String remark
    ) {
    }

    public record RecipeVersionSummaryVo(
            Long id,
            Integer versionNo,
            String status,
            String changeNote,
            Long submittedBy,
            Instant submittedAt,
            Long reviewedBy,
            Instant reviewedAt,
            String reviewComment,
            Instant effectiveAt,
            Instant expiredAt,
            String remark,
            Instant createdAt
    ) {
    }

    public record RecipeVersionVo(
            Long id,
            Long recipeId,
            Integer versionNo,
            String status,
            String changeNote,
            Long submittedBy,
            Instant submittedAt,
            Long reviewedBy,
            Instant reviewedAt,
            String reviewComment,
            Instant effectiveAt,
            Instant expiredAt,
            String remark,
            Instant createdAt,
            List<RecipeItemVo> items
    ) {
    }

    public record RecipeVo(
            Long id,
            Long siteId,
            String code,
            String name,
            String strengthGrade,
            String slump,
            String impermeabilityGrade,
            String usageScenario,
            String status,
            String remark,
            Instant createdAt,
            Long latestVersionId,
            Integer latestVersionNo,
            String latestVersionStatus,
            Long effectiveVersionId,
            Integer effectiveVersionNo
    ) {
    }

    public record RecipeDetailVo(
            RecipeVo recipe,
            List<RecipeVersionVo> versions
    ) {
    }

    public record RecipeCreateRequest(
            Long siteId,
            @NotBlank(message = "配方编码不能为空")
            @Size(max = 64, message = "配方编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "配方名称不能为空")
            @Size(max = 128, message = "配方名称长度不能超过 128 位")
            String name,
            @NotBlank(message = "强度等级不能为空")
            @Size(max = 64, message = "强度等级长度不能超过 64 位")
            String strengthGrade,
            @Size(max = 64, message = "坍落度长度不能超过 64 位")
            String slump,
            @Size(max = 64, message = "抗渗等级长度不能超过 64 位")
            String impermeabilityGrade,
            @Size(max = 256, message = "使用场景长度不能超过 256 位")
            String usageScenario,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @NotEmpty(message = "至少需要一条配方明细")
            @Valid
            List<RecipeItemRequest> items,
            @Size(max = 1000, message = "版本说明长度不能超过 1000 位")
            String changeNote
    ) {
    }

    public record RecipeUpdateRequest(
            @NotBlank(message = "配方名称不能为空")
            @Size(max = 128, message = "配方名称长度不能超过 128 位")
            String name,
            @NotBlank(message = "强度等级不能为空")
            @Size(max = 64, message = "强度等级长度不能超过 64 位")
            String strengthGrade,
            @Size(max = 64, message = "坍落度长度不能超过 64 位")
            String slump,
            @Size(max = 64, message = "抗渗等级长度不能超过 64 位")
            String impermeabilityGrade,
            @Size(max = 256, message = "使用场景长度不能超过 256 位")
            String usageScenario,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record RecipeVersionUpdateRequest(
            @Size(max = 1000, message = "版本说明长度不能超过 1000 位")
            String changeNote,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @NotEmpty(message = "至少需要一条配方明细")
            @Valid
            List<RecipeItemRequest> items
    ) {
    }

    public record RecipeVersionCreateRequest(
            @Size(max = 1000, message = "版本说明长度不能超过 1000 位")
            String changeNote,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @Valid
            List<RecipeItemRequest> items
    ) {
    }

    public record ReviewRequest(
            @Size(max = 1000, message = "审批意见长度不能超过 1000 位")
            String comment
    ) {
    }

    public record RecipeOption(
            Long id,
            String code,
            String name,
            String strengthGrade,
            String slump,
            String impermeabilityGrade
    ) {
    }

    public record RecipeVersionOption(
            Long recipeId,
            String recipeCode,
            String recipeName,
            Long versionId,
            Integer versionNo,
            String status,
            String strengthGrade
    ) {
    }
}
