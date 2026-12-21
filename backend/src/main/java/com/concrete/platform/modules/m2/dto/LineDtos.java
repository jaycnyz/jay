package com.concrete.platform.modules.m2.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class LineDtos {

    private LineDtos() {
    }

    public record SlotRequest(
            @NotBlank(message = "时段开始时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式需为 HH:mm")
            String startTime,
            @NotBlank(message = "时段结束时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式需为 HH:mm")
            String endTime,
            @NotNull(message = "时段产能不能为空")
            @DecimalMin(value = "0.01", message = "时段产能必须大于 0")
            BigDecimal capacity,
            @Size(max = 255, message = "备注长度不能超过 255 位")
            String remark
    ) {
    }

    public record SlotVo(
            Long id,
            String startTime,
            String endTime,
            BigDecimal capacity,
            String remark
    ) {
    }

    public record LineVo(
            Long id,
            Long siteId,
            String code,
            String name,
            String lineType,
            String capacityUnit,
            BigDecimal dailyCapacity,
            BigDecimal truckVolume,
            String overCapacityPolicy,
            String status,
            String remark,
            List<SlotVo> slots,
            Instant createdAt
    ) {
    }

    public record LineSaveRequest(
            Long siteId,
            @NotBlank(message = "产线编码不能为空")
            @Size(max = 64, message = "产线编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "产线名称不能为空")
            @Size(max = 128, message = "产线名称长度不能超过 128 位")
            String name,
            @Size(max = 32, message = "产线类型长度不能超过 32 位")
            String lineType,
            String capacityUnit,
            @NotNull(message = "每日产能不能为空")
            @DecimalMin(value = "0.01", message = "每日产能必须大于 0")
            BigDecimal dailyCapacity,
            @NotNull(message = "单车方量不能为空")
            @DecimalMin(value = "0.01", message = "单车方量必须大于 0")
            BigDecimal truckVolume,
            String overCapacityPolicy,
            String status,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark,
            @Valid
            List<SlotRequest> slots
    ) {
    }

    public record LineOption(
            Long id,
            Long siteId,
            String code,
            String name,
            String capacityUnit,
            BigDecimal dailyCapacity,
            BigDecimal truckVolume,
            String overCapacityPolicy
    ) {
    }
}
