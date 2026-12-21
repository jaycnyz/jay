package com.concrete.platform.modules.m2.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.modules.m2.entity.ProductionLine;
import com.concrete.platform.modules.m2.entity.ProductionLineSlot;
import com.concrete.platform.modules.m2.entity.ProductionTask;
import com.concrete.platform.modules.m2.repository.ProductionLineSlotRepository;
import com.concrete.platform.modules.m2.repository.ProductionTaskRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 产能校验：
 * - 单位由产线 capacity_unit 决定：VOLUME 按方量（m³）、TRUCK 按车次；
 * - 日产能：同一产线同一排产日期内所有未取消任务（排除当前任务自身）合计 + 本次负荷 <= daily_capacity；
 * - 时段产能：若配置了时段，与本次计划时段有交集的所有时段分别累加（同一任务计入其重叠的每个时段）并校验 <= slot.capacity；
 * - 策略：BLOCK 时存在超限直接拒绝并返回明细；WARN 时允许保存并返回提示。
 */
@Service
public class CapacityService {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final ProductionTaskRepository taskRepository;
    private final ProductionLineSlotRepository slotRepository;

    public CapacityService(ProductionTaskRepository taskRepository,
                           ProductionLineSlotRepository slotRepository) {
        this.taskRepository = taskRepository;
        this.slotRepository = slotRepository;
    }

    public BigDecimal loadOf(ProductionLine line, ProductionTask task) {
        if (ProductionLineService.UNIT_TRUCK.equals(line.getCapacityUnit())) {
            return BigDecimal.valueOf(task.getTruckCount() == null ? 0 : task.getTruckCount());
        }
        return task.getVolume() == null ? BigDecimal.ZERO : task.getVolume();
    }

    public String unitLabel(String unit) {
        return ProductionLineService.UNIT_TRUCK.equals(unit) ? "车次" : "m³";
    }

    public List<String> check(ProductionLine line, LocalDate planDate, LocalTime start, LocalTime end,
                              BigDecimal load, Long excludeTaskId) {
        List<ProductionTask> tasks = taskRepository
                .findByTenantIdAndLineIdAndPlanDateAndStatusNot(line.getTenantId(), line.getId(), planDate, "CANCELLED")
                .stream()
                .filter(t -> excludeTaskId == null || !Objects.equals(t.getId(), excludeTaskId))
                .toList();
        List<String> warnings = new ArrayList<>();
        String unit = unitLabel(line.getCapacityUnit());

        BigDecimal dailyUsed = tasks.stream().map(t -> loadOf(line, t))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dailyTotal = dailyUsed.add(load);
        if (dailyTotal.compareTo(line.getDailyCapacity()) > 0) {
            warnings.add(String.format("产线[%s] %s 日产能超限：已排 %s + 本次 %s = %s > 日产能 %s %s",
                    line.getName(), planDate, dailyUsed.stripTrailingZeros().toPlainString(),
                    load.stripTrailingZeros().toPlainString(), dailyTotal.stripTrailingZeros().toPlainString(),
                    line.getDailyCapacity().stripTrailingZeros().toPlainString(), unit));
        }

        List<ProductionLineSlot> slots = slotRepository.findByLineIdOrderByStartTimeAsc(line.getId());
        for (ProductionLineSlot slot : slots) {
            LocalTime slotStart = LocalTime.parse(slot.getStartTime());
            LocalTime slotEnd = LocalTime.parse(slot.getEndTime());
            if (!overlaps(start, end, slotStart, slotEnd)) {
                continue;
            }
            BigDecimal slotUsed = tasks.stream()
                    .filter(t -> {
                        LocalTime taskStart = t.getPlannedStart().atZone(BUSINESS_ZONE).toLocalTime();
                        LocalTime taskEnd = t.getPlannedEnd().atZone(BUSINESS_ZONE).toLocalTime();
                        return overlaps(taskStart, taskEnd, slotStart, slotEnd);
                    })
                    .map(t -> loadOf(line, t))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal slotTotal = slotUsed.add(load);
            if (slotTotal.compareTo(slot.getCapacity()) > 0) {
                warnings.add(String.format("产线[%s] %s 时段 %s-%s 产能超限：已排 %s + 本次 %s = %s > 时段产能 %s %s",
                        line.getName(), planDate, slot.getStartTime(), slot.getEndTime(),
                        slotUsed.stripTrailingZeros().toPlainString(), load.stripTrailingZeros().toPlainString(),
                        slotTotal.stripTrailingZeros().toPlainString(),
                        slot.getCapacity().stripTrailingZeros().toPlainString(), unit));
            }
        }

        if (!warnings.isEmpty() && ProductionLineService.POLICY_BLOCK.equals(line.getOverCapacityPolicy())) {
            throw BizException.badRequest("产线产能超限（阻止策略）：" + String.join("；", warnings));
        }
        return warnings;
    }

    private boolean overlaps(LocalTime start, LocalTime end, LocalTime otherStart, LocalTime otherEnd) {
        return start.isBefore(otherEnd) && end.isAfter(otherStart);
    }
}
