package com.concrete.platform.modules.m2.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class TaskDtos {

    private TaskDtos() {
    }

    public record TaskVo(
            Long id,
            Long siteId,
            String taskNo,
            Long orderId,
            String orderNo,
            String customerName,
            Long constructionSiteId,
            String constructionSiteName,
            Instant pouringTime,
            Long lineId,
            String lineName,
            LocalDate planDate,
            Instant plannedStart,
            Instant plannedEnd,
            Integer priority,
            Boolean isInserted,
            String strengthGrade,
            BigDecimal volume,
            BigDecimal truckVolume,
            Integer truckCount,
            String recipeVersionPlaceholder,
            Long recipeVersionId,
            String status,
            String remark,
            Instant createdAt,
            List<String> capacityWarnings
    ) {
    }

    public record TaskCreateRequest(
            @NotNull(message = "订单不能为空")
            Long orderId,
            @NotNull(message = "产线不能为空")
            Long lineId,
            @NotNull(message = "排产日期不能为空")
            LocalDate planDate,
            @NotBlank(message = "计划开始时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式需为 HH:mm")
            String startTime,
            @NotBlank(message = "计划结束时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式需为 HH:mm")
            String endTime,
            @DecimalMin(value = "0.01", message = "方量必须大于 0")
            BigDecimal volume,
            @Min(value = 1, message = "优先级范围 1-9（1 最高）")
            @Max(value = 9, message = "优先级范围 1-9（1 最高）")
            Integer priority,
            Boolean isInserted,
            @DecimalMin(value = "0.01", message = "单车方量必须大于 0")
            BigDecimal truckVolume,
            @Size(max = 64, message = "配合比版本占位长度不能超过 64 位")
            String recipeVersionPlaceholder,
            Long recipeVersionId,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record TaskUpdateRequest(
            @NotNull(message = "产线不能为空")
            Long lineId,
            @NotNull(message = "排产日期不能为空")
            LocalDate planDate,
            @NotBlank(message = "计划开始时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式需为 HH:mm")
            String startTime,
            @NotBlank(message = "计划结束时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "结束时间格式需为 HH:mm")
            String endTime,
            @NotNull(message = "方量不能为空")
            @DecimalMin(value = "0.01", message = "方量必须大于 0")
            BigDecimal volume,
            @Min(value = 1, message = "优先级范围 1-9（1 最高）")
            @Max(value = 9, message = "优先级范围 1-9（1 最高）")
            Integer priority,
            Boolean isInserted,
            @DecimalMin(value = "0.01", message = "单车方量必须大于 0")
            BigDecimal truckVolume,
            @Size(max = 64, message = "配合比版本占位长度不能超过 64 位")
            String recipeVersionPlaceholder,
            Long recipeVersionId,
            @Size(max = 500, message = "备注长度不能超过 500 位")
            String remark
    ) {
    }

    public record TaskCancelRequest(
            @Size(max = 500, message = "取消原因长度不能超过 500 位")
            String reason
    ) {
    }

    public record ScheduleDraftRequest(
            @NotEmpty(message = "请选择已确认订单")
            List<Long> orderIds,
            @NotNull(message = "产线不能为空")
            Long lineId,
            @NotNull(message = "排产日期不能为空")
            LocalDate planDate,
            @NotBlank(message = "开始时间不能为空")
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "开始时间格式需为 HH:mm")
            String startTime,
            @Min(value = 15, message = "单任务时长不能少于 15 分钟")
            @Max(value = 720, message = "单任务时长不能超过 720 分钟")
            Integer durationMinutes,
            @Min(value = 1, message = "优先级范围 1-9（1 最高）")
            @Max(value = 9, message = "优先级范围 1-9（1 最高）")
            Integer priority
    ) {
    }

    public record ScheduleDraftResult(
            List<TaskVo> tasks,
            List<String> warnings
    ) {
    }

    public record CapacitySlotVo(
            String startTime,
            String endTime,
            BigDecimal capacity,
            BigDecimal usedCapacity,
            boolean over
    ) {
    }

    public record CapacityRowVo(
            LocalDate planDate,
            Long lineId,
            String lineName,
            String capacityUnit,
            BigDecimal dailyCapacity,
            BigDecimal usedCapacity,
            boolean over,
            List<CapacitySlotVo> slots
    ) {
    }

    public record ConflictVo(
            String type,
            Long taskId,
            String taskNo,
            Long relatedTaskId,
            String relatedTaskNo,
            Long orderId,
            String orderNo,
            Long constructionSiteId,
            String constructionSiteName,
            Instant plannedStart,
            Instant plannedEnd,
            Instant requiredPouringTime,
            String message
    ) {
    }
}
