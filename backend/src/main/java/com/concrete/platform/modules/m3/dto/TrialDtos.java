package com.concrete.platform.modules.m3.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class TrialDtos {

    private TrialDtos() {
    }

    public record TrialCreateRequest(
            @NotNull(message = "配方不能为空")
            Long recipeId,
            @NotNull(message = "配方版本不能为空")
            Long versionId,
            @NotNull(message = "试配日期不能为空")
            LocalDate trialDate,
            @Size(max = 1000, message = "材料批次长度不能超过 1000 位")
            String materialBatches,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record TrialConclusionRequest(
            @Size(max = 64, message = "坍落度长度不能超过 64 位")
            String slump,
            @DecimalMin(value = "0", message = "7d 强度不能为负数")
            @Digits(integer = 8, fraction = 2, message = "7d 强度最多 8 位整数、2 位小数")
            BigDecimal strength7d,
            @DecimalMin(value = "0", message = "28d 强度不能为负数")
            @Digits(integer = 8, fraction = 2, message = "28d 强度最多 8 位整数、2 位小数")
            BigDecimal strength28d,
            @NotBlank(message = "试配结论不能为空")
            String conclusion,
            @Size(max = 1000, message = "备注长度不能超过 1000 位")
            String remark
    ) {
    }

    public record TrialVo(
            Long id,
            Long siteId,
            String trialNo,
            Long recipeId,
            String recipeCode,
            String recipeName,
            Long versionId,
            Integer versionNo,
            String strengthGrade,
            LocalDate trialDate,
            String materialBatches,
            String slump,
            BigDecimal strength7d,
            BigDecimal strength28d,
            String conclusion,
            String remark,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
