package com.concrete.platform.modules.m2.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class HandoverDtos {

    private HandoverDtos() {
    }

    public record HandoverVo(
            Long id,
            Long siteId,
            Long lineId,
            String lineName,
            LocalDate shiftDate,
            String shiftName,
            Long handoverUserId,
            String handoverUserName,
            BigDecimal outputVolume,
            Integer outputTrucks,
            String unfinishedSummary,
            String remark,
            Instant createdAt
    ) {
    }

    public record HandoverSaveRequest(
            @NotNull(message = "产线不能为空")
            Long lineId,
            @NotNull(message = "班次日期不能为空")
            LocalDate shiftDate,
            @NotBlank(message = "班次不能为空")
            @Size(max = 32, message = "班次长度不能超过 32 位")
            String shiftName,
            @DecimalMin(value = "0", message = "产量不能为负数")
            BigDecimal outputVolume,
            @Min(value = 0, message = "车次不能为负数")
            Integer outputTrucks,
            @Size(max = 2000, message = "未完任务摘要长度不能超过 2000 位")
            String unfinishedSummary,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }
}
