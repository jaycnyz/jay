package com.concrete.platform.modules.m2.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.entity.BizConstructionSite;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.entity.BizOrder;
import com.concrete.platform.modules.m1.repository.BizConstructionSiteRepository;
import com.concrete.platform.modules.m1.repository.BizCustomerRepository;
import com.concrete.platform.modules.m1.repository.BizOrderRepository;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskCancelRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskCreateRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskUpdateRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskVo;
import com.concrete.platform.modules.m2.entity.ProductionLine;
import com.concrete.platform.modules.m2.entity.ProductionTask;
import com.concrete.platform.modules.m2.repository.ProductionTaskRepository;
import com.concrete.platform.modules.m3.entity.MixRecipe;
import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import com.concrete.platform.modules.m3.repository.MixRecipeRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeVersionRepository;
import com.concrete.platform.modules.m3.service.M3Constants;
import com.concrete.platform.modules.m3.service.M3ScopeService;
import com.concrete.platform.modules.system.SystemConstants;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TaskService {

    private static final String DRAFT = "DRAFT";
    private static final String DISPATCHED = "DISPATCHED";
    private static final String IN_PRODUCTION = "IN_PRODUCTION";
    private static final String COMPLETED = "COMPLETED";
    private static final String CANCELLED = "CANCELLED";

    private final ProductionTaskRepository taskRepository;
    private final ProductionLineService lineService;
    private final CapacityService capacityService;
    private final BizOrderRepository orderRepository;
    private final BizCustomerRepository customerRepository;
    private final BizConstructionSiteRepository constructionSiteRepository;
    private final M2ScopeService scopeService;
    private final MixRecipeVersionRepository recipeVersionRepository;
    private final MixRecipeRepository recipeRepository;
    private final M3ScopeService m3ScopeService;

    public TaskService(ProductionTaskRepository taskRepository,
                       ProductionLineService lineService,
                       CapacityService capacityService,
                       BizOrderRepository orderRepository,
                       BizCustomerRepository customerRepository,
                       BizConstructionSiteRepository constructionSiteRepository,
                       M2ScopeService scopeService,
                       MixRecipeVersionRepository recipeVersionRepository,
                       MixRecipeRepository recipeRepository,
                       M3ScopeService m3ScopeService) {
        this.taskRepository = taskRepository;
        this.lineService = lineService;
        this.capacityService = capacityService;
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.constructionSiteRepository = constructionSiteRepository;
        this.scopeService = scopeService;
        this.recipeVersionRepository = recipeVersionRepository;
        this.recipeRepository = recipeRepository;
        this.m3ScopeService = m3ScopeService;
    }

    public PageResult<TaskVo> page(int page, int size, String keyword, String status, Long lineId, Long orderId,
                                   LocalDate startDate, LocalDate endDate) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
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
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("taskNo")), pattern),
                        cb.like(cb.lower(root.get("strengthGrade")), pattern)
                ));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (lineId != null) {
                predicates.add(cb.equal(root.get("lineId"), lineId));
            }
            if (orderId != null) {
                predicates.add(cb.equal(root.get("orderId"), orderId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("planDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("planDate"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<ProductionTask> result = taskRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.ASC, "planDate", "plannedStart", "priority", "id")));
        return PageResult.of(toVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    public TaskVo get(Long id) {
        LoginUser current = scopeService.current();
        ProductionTask task = findTask(id, current);
        return toVoList(List.of(task)).get(0);
    }

    @Transactional
    public TaskVo create(TaskCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizOrder order = requireOrder(request.orderId(), current);
        if (!"CONFIRMED".equals(order.getStatus()) && !"IN_PROGRESS".equals(order.getStatus())) {
            throw BizException.badRequest("仅已确认或执行中的订单可排产");
        }
        ProductionLine line = lineService.requireAccessibleLine(request.lineId(), current);
        if (!SystemConstants.STATUS_ENABLED.equals(line.getStatus())) {
            throw BizException.badRequest("产线已停用");
        }
        if (!line.getSiteId().equals(order.getSiteId())) {
            throw BizException.badRequest("产线与订单不属于同一站点");
        }
        LocalTime start = LocalTime.parse(request.startTime());
        LocalTime end = LocalTime.parse(request.endTime());
        if (!start.isBefore(end)) {
            throw BizException.badRequest("计划开始时间必须早于结束时间");
        }
        BigDecimal volume = request.volume() != null ? request.volume() : order.getVolume();
        if (volume == null || volume.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("方量必须大于 0");
        }
        BigDecimal truckVolume = request.truckVolume() != null ? request.truckVolume() : line.getTruckVolume();
        if (truckVolume == null || truckVolume.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("单车方量必须大于 0");
        }
        int truckCount = calcTruckCount(volume, truckVolume);
        BigDecimal load = ProductionLineService.UNIT_TRUCK.equals(line.getCapacityUnit())
                ? BigDecimal.valueOf(truckCount) : volume;
        List<String> warnings = capacityService.check(line, request.planDate(), start, end, load, null);

        ProductionTask task = new ProductionTask();
        task.setTenantId(tenantId);
        task.setSiteId(order.getSiteId());
        task.setTaskNo(generateTaskNo(tenantId));
        task.setOrderId(order.getId());
        task.setConstructionSiteId(order.getConstructionSiteId());
        task.setLineId(line.getId());
        task.setPlanDate(request.planDate());
        task.setPlannedStart(toInstant(request.planDate(), start));
        task.setPlannedEnd(toInstant(request.planDate(), end));
        task.setPriority(request.priority() == null ? 5 : request.priority());
        task.setIsInserted(Boolean.TRUE.equals(request.isInserted()));
        task.setStrengthGrade(order.getStrengthGrade());
        task.setVolume(volume);
        task.setTruckVolume(truckVolume);
        task.setTruckCount(truckCount);
        task.setRecipeVersionPlaceholder(trimToNull(request.recipeVersionPlaceholder()));
        task.setRecipeVersionId(resolveRecipeVersionId(request.recipeVersionId(), null, order, current));
        task.setStatus(DRAFT);
        task.setRemark(trimToNull(request.remark()));
        task.setCreatedBy(current.getId());
        task.setUpdatedBy(current.getId());
        taskRepository.save(task);
        return withWarnings(toVoList(List.of(task)).get(0), warnings);
    }

    @Transactional
    public TaskVo update(Long id, TaskUpdateRequest request) {
        LoginUser current = scopeService.current();
        ProductionTask task = findTask(id, current);
        if (!DRAFT.equals(task.getStatus()) && !DISPATCHED.equals(task.getStatus())) {
            throw BizException.badRequest("仅草稿或已下发任务单可调整");
        }
        BizOrder order = requireOrder(task.getOrderId(), current);
        ProductionLine line = lineService.requireAccessibleLine(request.lineId(), current);
        if (!SystemConstants.STATUS_ENABLED.equals(line.getStatus())) {
            throw BizException.badRequest("产线已停用");
        }
        if (!line.getSiteId().equals(order.getSiteId())) {
            throw BizException.badRequest("产线与订单不属于同一站点");
        }
        LocalTime start = LocalTime.parse(request.startTime());
        LocalTime end = LocalTime.parse(request.endTime());
        if (!start.isBefore(end)) {
            throw BizException.badRequest("计划开始时间必须早于结束时间");
        }
        BigDecimal truckVolume = request.truckVolume() != null ? request.truckVolume() : line.getTruckVolume();
        if (truckVolume == null || truckVolume.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("单车方量必须大于 0");
        }
        int truckCount = calcTruckCount(request.volume(), truckVolume);
        BigDecimal load = ProductionLineService.UNIT_TRUCK.equals(line.getCapacityUnit())
                ? BigDecimal.valueOf(truckCount) : request.volume();
        List<String> warnings = capacityService.check(line, request.planDate(), start, end, load, task.getId());

        task.setLineId(line.getId());
        task.setPlanDate(request.planDate());
        task.setPlannedStart(toInstant(request.planDate(), start));
        task.setPlannedEnd(toInstant(request.planDate(), end));
        task.setPriority(request.priority() == null ? task.getPriority() : request.priority());
        task.setIsInserted(request.isInserted() == null ? task.getIsInserted() : request.isInserted());
        task.setVolume(request.volume());
        task.setTruckVolume(truckVolume);
        task.setTruckCount(truckCount);
        task.setRecipeVersionPlaceholder(trimToNull(request.recipeVersionPlaceholder()));
        task.setRecipeVersionId(resolveRecipeVersionId(request.recipeVersionId(), task.getRecipeVersionId(),
                order, current));
        task.setRemark(trimToNull(request.remark()));
        task.setUpdatedBy(current.getId());
        taskRepository.save(task);
        return withWarnings(toVoList(List.of(task)).get(0), warnings);
    }

    private Long resolveRecipeVersionId(Long recipeVersionId, Long boundVersionId, BizOrder order,
                                        LoginUser current) {
        if (recipeVersionId == null) {
            return null;
        }
        long tenantId = scopeService.tenantId();
        MixRecipeVersion version = recipeVersionRepository.findByIdAndTenantId(recipeVersionId, tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(version.getRecipeId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        if (!recipe.getSiteId().equals(order.getSiteId())) {
            throw BizException.badRequest("配方版本与订单不属于同一站点");
        }
        m3ScopeService.assertSiteAccess(current, recipe.getSiteId());
        if (Objects.equals(recipeVersionId, boundVersionId)) {
            // 任务已绑定的版本：绑定时有效即可继续调整，不因版本后续失效而阻断
            if (!M3Constants.isVersionUsableForBoundTask(version.getStatus(), version.getEffectiveAt())) {
                throw BizException.badRequest("任务绑定的配方版本无效或从未生效，请重新绑定生效版本");
            }
            return version.getId();
        }
        // 新绑定仅允许当前生效版本
        if (!M3Constants.VERSION_EFFECTIVE.equals(version.getStatus())) {
            throw BizException.badRequest("仅已生效（EFFECTIVE）的配方版本可绑定任务单");
        }
        return version.getId();
    }

    @Transactional
    public TaskVo dispatch(Long id) {
        return transition(id, DRAFT, DISPATCHED, "仅草稿任务单可下发");
    }

    @Transactional
    public TaskVo start(Long id) {
        return transition(id, DISPATCHED, IN_PRODUCTION, "仅已下发任务单可开始生产");
    }

    @Transactional
    public TaskVo complete(Long id) {
        return transition(id, IN_PRODUCTION, COMPLETED, "仅生产中任务单可完成");
    }

    @Transactional
    public TaskVo cancel(Long id, TaskCancelRequest request) {
        LoginUser current = scopeService.current();
        ProductionTask task = findTask(id, current);
        if (COMPLETED.equals(task.getStatus())) {
            throw BizException.badRequest("已完成任务单不可取消");
        }
        if (CANCELLED.equals(task.getStatus())) {
            throw BizException.badRequest("任务单已取消");
        }
        task.setStatus(CANCELLED);
        String reason = request == null ? null : trimToNull(request.reason());
        if (reason != null) {
            String base = task.getRemark() == null ? "" : task.getRemark() + "；";
            task.setRemark(trimToNull(base + "取消原因：" + reason));
        }
        task.setUpdatedBy(current.getId());
        taskRepository.save(task);
        return toVoList(List.of(task)).get(0);
    }

    public ProductionTask requireAccessibleTask(Long id, LoginUser current) {
        return findTask(id, current);
    }

    private TaskVo transition(Long id, String fromStatus, String toStatus, String errorMessage) {
        LoginUser current = scopeService.current();
        ProductionTask task = findTask(id, current);
        if (!fromStatus.equals(task.getStatus())) {
            throw BizException.badRequest(errorMessage);
        }
        task.setStatus(toStatus);
        task.setUpdatedBy(current.getId());
        taskRepository.save(task);
        return toVoList(List.of(task)).get(0);
    }

    private ProductionTask findTask(Long id, LoginUser current) {
        ProductionTask task = taskRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("任务单不存在"));
        scopeService.assertAccess(current, task.getSiteId(), task.getCreatedBy());
        return task;
    }

    private BizOrder requireOrder(Long orderId, LoginUser current) {
        BizOrder order = orderRepository.findByIdAndTenantId(orderId, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        scopeService.assertAccess(current, order.getSiteId(), order.getCreatedBy());
        return order;
    }

    public int calcTruckCount(BigDecimal volume, BigDecimal truckVolume) {
        return volume.divide(truckVolume, 0, RoundingMode.CEILING).intValue();
    }

    public Instant toInstant(LocalDate planDate, LocalTime time) {
        return planDate.atTime(time).atZone(CapacityService.BUSINESS_ZONE).toInstant();
    }

    public List<TaskVo> toVoList(List<ProductionTask> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = tasks.stream().map(ProductionTask::getOrderId).filter(Objects::nonNull).distinct().toList();
        Map<Long, BizOrder> orderMap = orderRepository.findAllById(orderIds).stream()
                .collect(Collectors.toMap(BizOrder::getId, Function.identity()));
        List<Long> customerIds = orderMap.values().stream().map(BizOrder::getCustomerId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, BizCustomer> customerMap = customerRepository.findAllById(customerIds).stream()
                .collect(Collectors.toMap(BizCustomer::getId, Function.identity()));
        Map<Long, BizConstructionSite> siteMap = constructionSiteRepository.findAllById(
                        tasks.stream().map(ProductionTask::getConstructionSiteId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizConstructionSite::getId, Function.identity()));
        Map<Long, ProductionLine> lineMap = new HashMap<>();
        lineService.listAccessibleLines(scopeService.current())
                .forEach(line -> lineMap.put(line.getId(), line));
        return tasks.stream().map(task -> {
            BizOrder order = orderMap.get(task.getOrderId());
            BizCustomer customer = order == null ? null : customerMap.get(order.getCustomerId());
            BizConstructionSite site = siteMap.get(task.getConstructionSiteId());
            ProductionLine line = lineMap.get(task.getLineId());
            return new TaskVo(task.getId(), task.getSiteId(), task.getTaskNo(), task.getOrderId(),
                    order == null ? null : order.getOrderNo(), customer == null ? null : customer.getName(),
                    task.getConstructionSiteId(), site == null ? null : site.getName(),
                    order == null ? null : order.getPouringTime(), task.getLineId(),
                    line == null ? null : line.getName(), task.getPlanDate(), task.getPlannedStart(),
                    task.getPlannedEnd(), task.getPriority(), task.getIsInserted(), task.getStrengthGrade(),
                    task.getVolume(), task.getTruckVolume(), task.getTruckCount(),
                    task.getRecipeVersionPlaceholder(), task.getRecipeVersionId(), task.getStatus(), task.getRemark(),
                    task.getCreatedAt(), List.of());
        }).toList();
    }

    public TaskVo withWarnings(TaskVo vo, List<String> warnings) {
        return new TaskVo(vo.id(), vo.siteId(), vo.taskNo(), vo.orderId(), vo.orderNo(), vo.customerName(),
                vo.constructionSiteId(), vo.constructionSiteName(), vo.pouringTime(), vo.lineId(), vo.lineName(),
                vo.planDate(), vo.plannedStart(), vo.plannedEnd(), vo.priority(), vo.isInserted(),
                vo.strengthGrade(), vo.volume(), vo.truckVolume(), vo.truckCount(), vo.recipeVersionPlaceholder(),
                vo.recipeVersionId(), vo.status(), vo.remark(), vo.createdAt(),
                warnings == null ? List.of() : warnings);
    }

    private String generateTaskNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "TSK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!taskRepository.existsByTenantIdAndTaskNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成任务单号失败，请重试");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
