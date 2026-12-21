package com.concrete.platform.modules.m2.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.entity.BizConstructionSite;
import com.concrete.platform.modules.m1.entity.BizOrder;
import com.concrete.platform.modules.m1.repository.BizConstructionSiteRepository;
import com.concrete.platform.modules.m1.repository.BizOrderRepository;
import com.concrete.platform.modules.m2.dto.TaskDtos.CapacityRowVo;
import com.concrete.platform.modules.m2.dto.TaskDtos.CapacitySlotVo;
import com.concrete.platform.modules.m2.dto.TaskDtos.ConflictVo;
import com.concrete.platform.modules.m2.dto.TaskDtos.ScheduleDraftRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.ScheduleDraftResult;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskVo;
import com.concrete.platform.modules.m2.entity.ProductionLine;
import com.concrete.platform.modules.m2.entity.ProductionLineSlot;
import com.concrete.platform.modules.m2.entity.ProductionTask;
import com.concrete.platform.modules.m2.repository.ProductionLineSlotRepository;
import com.concrete.platform.modules.m2.repository.ProductionTaskRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ScheduleService {

    private static final ZoneId BUSINESS_ZONE = CapacityService.BUSINESS_ZONE;
    private static final String CANCELLED = "CANCELLED";

    private final ProductionTaskRepository taskRepository;
    private final ProductionLineSlotRepository slotRepository;
    private final ProductionLineService lineService;
    private final CapacityService capacityService;
    private final TaskService taskService;
    private final BizOrderRepository orderRepository;
    private final BizConstructionSiteRepository constructionSiteRepository;
    private final M2ScopeService scopeService;

    public ScheduleService(ProductionTaskRepository taskRepository,
                           ProductionLineSlotRepository slotRepository,
                           ProductionLineService lineService,
                           CapacityService capacityService,
                           TaskService taskService,
                           BizOrderRepository orderRepository,
                           BizConstructionSiteRepository constructionSiteRepository,
                           M2ScopeService scopeService) {
        this.taskRepository = taskRepository;
        this.slotRepository = slotRepository;
        this.lineService = lineService;
        this.capacityService = capacityService;
        this.taskService = taskService;
        this.orderRepository = orderRepository;
        this.constructionSiteRepository = constructionSiteRepository;
        this.scopeService = scopeService;
    }

    /**
     * 从已确认订单顺序生成排产草稿（非自动优化算法：按请求开始时间与单任务时长依次排布，可后续人工调整/插单）。
     */
    @Transactional
    public ScheduleDraftResult generateDrafts(ScheduleDraftRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        ProductionLine line = lineService.requireAccessibleLine(request.lineId(), current);
        if (!"ENABLED".equals(line.getStatus())) {
            throw BizException.badRequest("产线已停用");
        }
        int duration = request.durationMinutes() == null ? 120 : request.durationMinutes();
        int priority = request.priority() == null ? 5 : request.priority();
        LocalTime cursor = LocalTime.parse(request.startTime());
        List<Long> orderIds = request.orderIds().stream().filter(Objects::nonNull).distinct().toList();
        if (orderIds.isEmpty()) {
            throw BizException.badRequest("请选择已确认订单");
        }
        List<ProductionTask> created = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        for (Long orderId : orderIds) {
            BizOrder order = orderRepository.findByIdAndTenantId(orderId, tenantId)
                    .orElseThrow(() -> BizException.notFound("订单不存在"));
            scopeService.assertAccess(current, order.getSiteId(), order.getCreatedBy());
            if (!line.getSiteId().equals(order.getSiteId())) {
                throw BizException.badRequest("产线与订单不属于同一站点：" + order.getOrderNo());
            }
            if (!"CONFIRMED".equals(order.getStatus())) {
                throw BizException.badRequest("仅已确认订单可生成排产草稿：" + order.getOrderNo());
            }
            if (taskRepository.existsByTenantIdAndOrderIdAndStatusNot(tenantId, orderId, CANCELLED)) {
                throw BizException.badRequest("订单已存在未取消的任务单，请使用插单或任务单调整：" + order.getOrderNo());
            }
            LocalTime start = cursor;
            LocalTime end = cursor.plusMinutes(duration);
            if (!end.isAfter(start)) {
                throw BizException.badRequest("排产时段超出当日 24:00，请调整开始时间或单任务时长");
            }
            int truckCount = taskService.calcTruckCount(order.getVolume(), line.getTruckVolume());
            BigDecimal load = ProductionLineService.UNIT_TRUCK.equals(line.getCapacityUnit())
                    ? BigDecimal.valueOf(truckCount) : order.getVolume();
            warnings.addAll(capacityService.check(line, request.planDate(), start, end, load, null));

            ProductionTask task = new ProductionTask();
            task.setTenantId(tenantId);
            task.setSiteId(order.getSiteId());
            task.setTaskNo(generateTaskNo(tenantId));
            task.setOrderId(order.getId());
            task.setConstructionSiteId(order.getConstructionSiteId());
            task.setLineId(line.getId());
            task.setPlanDate(request.planDate());
            task.setPlannedStart(taskService.toInstant(request.planDate(), start));
            task.setPlannedEnd(taskService.toInstant(request.planDate(), end));
            task.setPriority(priority);
            task.setIsInserted(false);
            task.setStrengthGrade(order.getStrengthGrade());
            task.setVolume(order.getVolume());
            task.setTruckVolume(line.getTruckVolume());
            task.setTruckCount(truckCount);
            task.setStatus("DRAFT");
            task.setRemark("由已确认订单生成排产草稿");
            task.setCreatedBy(current.getId());
            task.setUpdatedBy(current.getId());
            taskRepository.save(task);
            created.add(task);
            cursor = end;
        }
        List<TaskVo> taskVos = taskService.toVoList(created);
        return new ScheduleDraftResult(taskVos, warnings);
    }

    public List<CapacityRowVo> capacity(LocalDate startDate, LocalDate endDate, Long lineId) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        LocalDate start = startDate == null ? LocalDate.now(BUSINESS_ZONE) : startDate;
        LocalDate end = endDate == null ? start.plusDays(6) : endDate;
        validateRange(start, end);
        List<ProductionLine> lines;
        if (lineId != null) {
            lines = List.of(lineService.requireAccessibleLine(lineId, current));
        } else {
            lines = lineService.listAccessibleLines(current);
        }
        if (lines.isEmpty()) {
            return List.of();
        }
        List<Long> lineIds = lines.stream().map(ProductionLine::getId).toList();
        List<ProductionTask> tasks = taskRepository
                .findByTenantIdAndLineIdInAndPlanDateBetweenAndStatusNot(tenantId, lineIds, start, end, CANCELLED);
        Map<String, List<ProductionTask>> taskMap = tasks.stream()
                .collect(Collectors.groupingBy(t -> t.getLineId() + "#" + t.getPlanDate()));
        Map<Long, List<ProductionLineSlot>> slotMap = new HashMap<>();
        slotRepository.findByLineIdInOrderByLineIdAscStartTimeAsc(lineIds)
                .forEach(slot -> slotMap.computeIfAbsent(slot.getLineId(), k -> new ArrayList<>()).add(slot));

        List<CapacityRowVo> rows = new ArrayList<>();
        for (ProductionLine line : lines) {
            List<ProductionLineSlot> slots = slotMap.getOrDefault(line.getId(), List.of());
            for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
                List<ProductionTask> dayTasks = taskMap.getOrDefault(line.getId() + "#" + date, List.of());
                BigDecimal used = dayTasks.stream().map(t -> capacityService.loadOf(line, t))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                List<CapacitySlotVo> slotVos = new ArrayList<>();
                for (ProductionLineSlot slot : slots) {
                    LocalTime slotStart = LocalTime.parse(slot.getStartTime());
                    LocalTime slotEnd = LocalTime.parse(slot.getEndTime());
                    BigDecimal slotUsed = dayTasks.stream()
                            .filter(t -> overlaps(t.getPlannedStart().atZone(BUSINESS_ZONE).toLocalTime(),
                                    t.getPlannedEnd().atZone(BUSINESS_ZONE).toLocalTime(), slotStart, slotEnd))
                            .map(t -> capacityService.loadOf(line, t))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    slotVos.add(new CapacitySlotVo(slot.getStartTime(), slot.getEndTime(), slot.getCapacity(),
                            slotUsed, slotUsed.compareTo(slot.getCapacity()) > 0));
                }
                rows.add(new CapacityRowVo(date, line.getId(), line.getName(), line.getCapacityUnit(),
                        line.getDailyCapacity(), used, used.compareTo(line.getDailyCapacity()) > 0, slotVos));
            }
        }
        return rows;
    }

    public List<ConflictVo> conflicts(LocalDate startDate, LocalDate endDate) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        LocalDate start = startDate == null ? LocalDate.now(BUSINESS_ZONE) : startDate;
        LocalDate end = endDate == null ? start.plusDays(6) : endDate;
        validateRange(start, end);
        Specification<ProductionTask> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
                    if (current.getSiteId() == null) {
                        predicates.add(cb.disjunction());
                    } else {
                        predicates.add(cb.equal(root.get("siteId"), current.getSiteId()));
                    }
                } else {
                    predicates.add(cb.equal(root.get("createdBy"), current.getId()));
                }
            }
            predicates.add(cb.greaterThanOrEqualTo(root.get("planDate"), start));
            predicates.add(cb.lessThanOrEqualTo(root.get("planDate"), end));
            predicates.add(cb.notEqual(root.get("status"), CANCELLED));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        List<ProductionTask> tasks = taskRepository.findAll(spec);
        if (tasks.isEmpty()) {
            return List.of();
        }
        Map<Long, BizOrder> orderMap = orderRepository.findAllById(
                        tasks.stream().map(ProductionTask::getOrderId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizOrder::getId, Function.identity()));
        Map<Long, BizConstructionSite> siteMap = constructionSiteRepository.findAllById(
                        tasks.stream().map(ProductionTask::getConstructionSiteId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizConstructionSite::getId, Function.identity()));
        List<ConflictVo> conflicts = new ArrayList<>();
        Map<Long, List<ProductionTask>> bySite = new LinkedHashMap<>();
        for (ProductionTask task : tasks) {
            BizOrder order = orderMap.get(task.getOrderId());
            BizConstructionSite site = siteMap.get(task.getConstructionSiteId());
            String siteName = site == null ? null : site.getName();
            if (order != null && (task.getPlannedStart().isAfter(order.getPouringTime())
                    || task.getPlannedEnd().isBefore(order.getPouringTime()))) {
                conflicts.add(new ConflictVo("ORDER_TIME", task.getId(), task.getTaskNo(), null, null,
                        order.getId(), order.getOrderNo(), task.getConstructionSiteId(), siteName,
                        task.getPlannedStart(), task.getPlannedEnd(), order.getPouringTime(),
                        "排产时段未覆盖订单要求浇筑时间"));
            }
            bySite.computeIfAbsent(task.getConstructionSiteId(), k -> new ArrayList<>()).add(task);
        }
        for (List<ProductionTask> siteTasks : bySite.values()) {
            List<ProductionTask> sorted = siteTasks.stream()
                    .sorted(Comparator.comparing(ProductionTask::getPlannedStart))
                    .toList();
            for (int i = 0; i < sorted.size(); i++) {
                for (int j = i + 1; j < sorted.size(); j++) {
                    ProductionTask a = sorted.get(i);
                    ProductionTask b = sorted.get(j);
                    if (a.getPlannedStart().isBefore(b.getPlannedEnd()) && b.getPlannedStart().isBefore(a.getPlannedEnd())) {
                        BizOrder orderA = orderMap.get(a.getOrderId());
                        BizConstructionSite site = siteMap.get(a.getConstructionSiteId());
                        conflicts.add(new ConflictVo("SITE_OVERLAP", a.getId(), a.getTaskNo(),
                                b.getId(), b.getTaskNo(), a.getOrderId(),
                                orderA == null ? null : orderA.getOrderNo(), a.getConstructionSiteId(),
                                site == null ? null : site.getName(), a.getPlannedStart(), a.getPlannedEnd(), null,
                                "同一工地排产时段重叠：" + a.getTaskNo() + " 与 " + b.getTaskNo()));
                    }
                }
            }
        }
        return conflicts;
    }

    private void validateRange(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw BizException.badRequest("结束日期不能早于开始日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > 62) {
            throw BizException.badRequest("查询日期范围不能超过 62 天");
        }
    }

    private boolean overlaps(LocalTime start, LocalTime end, LocalTime otherStart, LocalTime otherEnd) {
        return start.isBefore(otherEnd) && end.isAfter(otherStart);
    }

    private String generateTaskNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "TSK-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!taskRepository.existsByTenantIdAndTaskNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成任务单号失败，请重试");
    }
}
