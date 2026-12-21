package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.dto.OrderDtos.DateSummary;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderChangeLogVo;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderChangeRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderDashboardVo;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderSaveRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderVoidRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderVo;
import com.concrete.platform.modules.m1.dto.OrderDtos.SiteSummary;
import com.concrete.platform.modules.m1.dto.OrderDtos.StatusSummary;
import com.concrete.platform.modules.m1.entity.BizConstructionSite;
import com.concrete.platform.modules.m1.entity.BizContract;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.entity.BizOrder;
import com.concrete.platform.modules.m1.entity.BizOrderChangeLog;
import com.concrete.platform.modules.m1.repository.BizConstructionSiteRepository;
import com.concrete.platform.modules.m1.repository.BizContractRepository;
import com.concrete.platform.modules.m1.repository.BizCustomerRepository;
import com.concrete.platform.modules.m1.repository.BizOrderChangeLogRepository;
import com.concrete.platform.modules.m1.repository.BizOrderRepository;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String COMPLETED = "COMPLETED";
    private static final String CANCELLED = "CANCELLED";
    private static final String VOIDED = "VOIDED";
    private static final List<String> STATUS_ORDER = List.of(
            DRAFT, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, VOIDED);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final BizOrderRepository orderRepository;
    private final BizOrderChangeLogRepository changeLogRepository;
    private final BizCustomerRepository customerRepository;
    private final BizConstructionSiteRepository constructionSiteRepository;
    private final BizContractRepository contractRepository;
    private final M1ScopeService scopeService;

    public OrderService(BizOrderRepository orderRepository,
                        BizOrderChangeLogRepository changeLogRepository,
                        BizCustomerRepository customerRepository,
                        BizConstructionSiteRepository constructionSiteRepository,
                        BizContractRepository contractRepository,
                        M1ScopeService scopeService) {
        this.orderRepository = orderRepository;
        this.changeLogRepository = changeLogRepository;
        this.customerRepository = customerRepository;
        this.constructionSiteRepository = constructionSiteRepository;
        this.contractRepository = contractRepository;
        this.scopeService = scopeService;
    }

    public PageResult<OrderVo> page(int page, int size, String keyword, Long customerId, Long constructionSiteId,
                                    String status, Instant startTime, Instant endTime) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applyScopePredicate(current, root, cb, predicates);
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("orderNo")), pattern),
                        cb.like(cb.lower(root.get("strengthGrade")), pattern)
                ));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (constructionSiteId != null) {
                predicates.add(cb.equal(root.get("constructionSiteId"), constructionSiteId));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("pouringTime"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("pouringTime"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<BizOrder> result = orderRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "pouringTime", "id")));
        return PageResult.of(toVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    public OrderVo get(Long id) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        return toVoList(List.of(order)).get(0);
    }

    @Transactional
    public OrderVo create(OrderSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        ValidatedRefs refs = validateRefs(request, current);
        String orderNo = trimToNull(request.orderNo());
        if (orderNo == null) {
            orderNo = generateOrderNo(tenantId);
        } else if (orderRepository.existsByTenantIdAndOrderNo(tenantId, orderNo)) {
            throw BizException.conflict("订单编号已存在");
        }
        BizOrder order = new BizOrder();
        order.setTenantId(tenantId);
        order.setSiteId(refs.customer().getSiteId());
        order.setOrderNo(orderNo);
        order.setCustomerId(refs.customer().getId());
        order.setConstructionSiteId(refs.constructionSite().getId());
        order.setContractId(refs.contract() == null ? null : refs.contract().getId());
        order.setStrengthGrade(request.strengthGrade().trim());
        order.setVolume(request.volume());
        order.setPouringTime(request.pouringTime());
        order.setSlump(trimToNull(request.slump()));
        order.setPumpMethod(trimToNull(request.pumpMethod()));
        order.setSpecialRequirements(trimToNull(request.specialRequirements()));
        order.setStatus(DRAFT);
        order.setRemark(trimToNull(request.remark()));
        order.setCreatedBy(current.getId());
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toVoList(List.of(order)).get(0);
    }

    @Transactional
    public OrderVo update(Long id, OrderSaveRequest request) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        if (!DRAFT.equals(order.getStatus())) {
            throw BizException.badRequest("仅草稿状态订单可编辑");
        }
        ValidatedRefs refs = validateRefs(request, current);
        order.setSiteId(refs.customer().getSiteId());
        order.setCustomerId(refs.customer().getId());
        order.setConstructionSiteId(refs.constructionSite().getId());
        order.setContractId(refs.contract() == null ? null : refs.contract().getId());
        order.setStrengthGrade(request.strengthGrade().trim());
        order.setVolume(request.volume());
        order.setPouringTime(request.pouringTime());
        order.setSlump(trimToNull(request.slump()));
        order.setPumpMethod(trimToNull(request.pumpMethod()));
        order.setSpecialRequirements(trimToNull(request.specialRequirements()));
        order.setRemark(trimToNull(request.remark()));
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toVoList(List.of(order)).get(0);
    }

    @Transactional
    public OrderVo confirm(Long id) {
        return transition(id, DRAFT, CONFIRMED, "仅草稿状态订单可确认");
    }

    @Transactional
    public OrderVo start(Long id) {
        return transition(id, CONFIRMED, IN_PROGRESS, "仅已确认订单可开始执行");
    }

    @Transactional
    public OrderVo complete(Long id) {
        return transition(id, IN_PROGRESS, COMPLETED, "仅执行中订单可完成");
    }

    @Transactional
    public OrderVo change(Long id, OrderChangeRequest request) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        if (COMPLETED.equals(order.getStatus()) || CANCELLED.equals(order.getStatus()) || VOIDED.equals(order.getStatus())) {
            throw BizException.badRequest("当前订单状态不允许变更");
        }
        String changeType = request.changeType() == null ? "" : request.changeType().trim().toUpperCase();
        switch (changeType) {
            case "QUANTITY" -> {
                if (request.volume() == null || request.volume().compareTo(BigDecimal.ZERO) <= 0) {
                    throw BizException.badRequest("改量必须填写大于 0 的方量");
                }
                String oldValue = order.getVolume().stripTrailingZeros().toPlainString();
                String newValue = request.volume().stripTrailingZeros().toPlainString();
                order.setVolume(request.volume());
                order.setUpdatedBy(current.getId());
                orderRepository.save(order);
                addChangeLog(order, "QUANTITY", "volume", oldValue, newValue,
                        reasonOrDefault(request.reason(), "订单改量"), current);
            }
            case "TIME" -> {
                if (request.pouringTime() == null) {
                    throw BizException.badRequest("改时间必须填写新的浇筑时间");
                }
                String oldValue = order.getPouringTime().toString();
                String newValue = request.pouringTime().toString();
                order.setPouringTime(request.pouringTime());
                order.setUpdatedBy(current.getId());
                orderRepository.save(order);
                addChangeLog(order, "TIME", "pouring_time", oldValue, newValue,
                        reasonOrDefault(request.reason(), "订单改时间"), current);
            }
            case "CANCEL" -> {
                if (!DRAFT.equals(order.getStatus()) && !CONFIRMED.equals(order.getStatus())
                        && !IN_PROGRESS.equals(order.getStatus())) {
                    throw BizException.badRequest("当前订单状态不允许取消");
                }
                String oldStatus = order.getStatus();
                order.setStatus(CANCELLED);
                order.setUpdatedBy(current.getId());
                orderRepository.save(order);
                addChangeLog(order, "CANCEL", "status", oldStatus, CANCELLED,
                        reasonOrDefault(request.reason(), "订单取消"), current);
            }
            default -> throw BizException.badRequest("不支持的变更类型，仅支持 QUANTITY / TIME / CANCEL");
        }
        return toVoList(List.of(order)).get(0);
    }

    @Transactional
    public OrderVo voidOrder(Long id, OrderVoidRequest request) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        if (COMPLETED.equals(order.getStatus())) {
            throw BizException.badRequest("已完成订单不可作废");
        }
        if (VOIDED.equals(order.getStatus())) {
            throw BizException.badRequest("订单已作废");
        }
        String oldStatus = order.getStatus();
        order.setStatus(VOIDED);
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        addChangeLog(order, "VOID", "status", oldStatus, VOIDED,
                reasonOrDefault(request == null ? null : request.reason(), "订单作废"), current);
        return toVoList(List.of(order)).get(0);
    }

    public List<OrderChangeLogVo> changes(Long id) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        return changeLogRepository.findByOrderIdOrderByCreatedAtDescIdDesc(order.getId()).stream()
                .map(log -> new OrderChangeLogVo(log.getId(), log.getOrderId(), log.getChangeType(),
                        log.getFieldName(), log.getOldValue(), log.getNewValue(), log.getReason(),
                        log.getOperatorId(), log.getOperatorName(), log.getCreatedAt()))
                .toList();
    }

    public OrderDashboardVo dashboard(Instant startTime, Instant endTime) {
        if (startTime != null && endTime != null && endTime.isBefore(startTime)) {
            throw BizException.badRequest("结束时间不能早于开始时间");
        }
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applyScopePredicate(current, root, cb, predicates);
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("pouringTime"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("pouringTime"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        List<BizOrder> orders = orderRepository.findAll(spec);
        long totalCount = orders.size();
        BigDecimal totalVolume = BigDecimal.ZERO;
        Map<String, Agg> statusMap = new LinkedHashMap<>();
        Map<Long, Agg> siteMap = new LinkedHashMap<>();
        Map<LocalDate, Agg> dateMap = new TreeMap<>();
        for (BizOrder order : orders) {
            BigDecimal volume = order.getVolume() == null ? BigDecimal.ZERO : order.getVolume();
            totalVolume = totalVolume.add(volume);
            statusMap.computeIfAbsent(order.getStatus(), k -> new Agg()).add(volume);
            siteMap.computeIfAbsent(order.getConstructionSiteId(), k -> new Agg()).add(volume);
            LocalDate date = order.getPouringTime().atZone(BUSINESS_ZONE).toLocalDate();
            dateMap.computeIfAbsent(date, k -> new Agg()).add(volume);
        }
        List<StatusSummary> statusSummary = new ArrayList<>();
        for (String status : STATUS_ORDER) {
            Agg agg = statusMap.get(status);
            if (agg != null) {
                statusSummary.add(new StatusSummary(status, agg.count, agg.volume));
            }
        }
        Map<Long, BizConstructionSite> siteEntityMap = constructionSiteRepository.findAllById(siteMap.keySet())
                .stream().collect(Collectors.toMap(BizConstructionSite::getId, Function.identity()));
        List<SiteSummary> siteSummary = siteMap.entrySet().stream()
                .map(entry -> {
                    BizConstructionSite site = siteEntityMap.get(entry.getKey());
                    return new SiteSummary(entry.getKey(), site == null ? null : site.getName(),
                            entry.getValue().count, entry.getValue().volume);
                })
                .toList();
        List<DateSummary> dateSummary = dateMap.entrySet().stream()
                .map(entry -> new DateSummary(entry.getKey(), entry.getValue().count, entry.getValue().volume))
                .toList();
        return new OrderDashboardVo(totalCount, totalVolume, statusSummary, siteSummary, dateSummary);
    }

    private OrderVo transition(Long id, String fromStatus, String toStatus, String errorMessage) {
        LoginUser current = scopeService.current();
        BizOrder order = findOrder(id, current);
        if (!fromStatus.equals(order.getStatus())) {
            throw BizException.badRequest(errorMessage);
        }
        order.setStatus(toStatus);
        order.setUpdatedBy(current.getId());
        orderRepository.save(order);
        return toVoList(List.of(order)).get(0);
    }

    private BizOrder findOrder(Long id, LoginUser current) {
        BizOrder order = orderRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        scopeService.assertAccess(current, order.getSiteId(), order.getCreatedBy());
        return order;
    }

    private record ValidatedRefs(BizCustomer customer, BizConstructionSite constructionSite, BizContract contract) {
    }

    private ValidatedRefs validateRefs(OrderSaveRequest request, LoginUser current) {
        long tenantId = scopeService.tenantId();
        BizCustomer customer = customerRepository.findByIdAndTenantId(request.customerId(), tenantId)
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        if (!SystemConstants.STATUS_ENABLED.equals(customer.getStatus())) {
            throw BizException.badRequest("客户已停用");
        }
        BizConstructionSite constructionSite = constructionSiteRepository
                .findByIdAndTenantId(request.constructionSiteId(), tenantId)
                .orElseThrow(() -> BizException.notFound("工地不存在"));
        scopeService.assertAccess(current, constructionSite.getSiteId(), constructionSite.getCreatedBy());
        if (!constructionSite.getCustomerId().equals(customer.getId())) {
            throw BizException.badRequest("工地不属于所选客户");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(constructionSite.getStatus())) {
            throw BizException.badRequest("工地已停用");
        }
        BizContract contract = null;
        if (request.contractId() != null) {
            contract = contractRepository.findByIdAndTenantId(request.contractId(), tenantId)
                    .orElseThrow(() -> BizException.notFound("合同不存在"));
            scopeService.assertAccess(current, contract.getSiteId(), contract.getCreatedBy());
            if (!contract.getCustomerId().equals(customer.getId())) {
                throw BizException.badRequest("合同不属于所选客户");
            }
            if (!"ACTIVE".equals(contract.getStatus())) {
                throw BizException.badRequest("合同未生效");
            }
        }
        return new ValidatedRefs(customer, constructionSite, contract);
    }

    private void addChangeLog(BizOrder order, String changeType, String fieldName, String oldValue,
                              String newValue, String reason, LoginUser current) {
        BizOrderChangeLog log = new BizOrderChangeLog();
        log.setTenantId(order.getTenantId());
        log.setSiteId(order.getSiteId());
        log.setOrderId(order.getId());
        log.setChangeType(changeType);
        log.setFieldName(fieldName);
        log.setOldValue(oldValue);
        log.setNewValue(newValue);
        log.setReason(reason);
        log.setOperatorId(current.getId());
        log.setOperatorName(StringUtils.hasText(current.getRealName()) ? current.getRealName() : current.getUsername());
        changeLogRepository.save(log);
    }

    private void applyScopePredicate(LoginUser current, jakarta.persistence.criteria.Root<BizOrder> root,
                                     jakarta.persistence.criteria.CriteriaBuilder cb, List<Predicate> predicates) {
        if (current.isAllScope()) {
            return;
        }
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

    private String generateOrderNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "ORD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!orderRepository.existsByTenantIdAndOrderNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成订单编号失败，请重试");
    }

    private List<OrderVo> toVoList(List<BizOrder> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<Long, BizCustomer> customerMap = customerRepository.findAllById(
                        orders.stream().map(BizOrder::getCustomerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizCustomer::getId, Function.identity()));
        Map<Long, BizConstructionSite> siteMap = constructionSiteRepository.findAllById(
                        orders.stream().map(BizOrder::getConstructionSiteId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizConstructionSite::getId, Function.identity()));
        List<Long> contractIds = orders.stream().map(BizOrder::getContractId).filter(Objects::nonNull).distinct().toList();
        Map<Long, BizContract> contractMap = contractIds.isEmpty() ? Map.of()
                : contractRepository.findAllById(contractIds).stream()
                .collect(Collectors.toMap(BizContract::getId, Function.identity()));
        return orders.stream().map(order -> {
            BizCustomer customer = customerMap.get(order.getCustomerId());
            BizConstructionSite site = siteMap.get(order.getConstructionSiteId());
            BizContract contract = order.getContractId() == null ? null : contractMap.get(order.getContractId());
            return new OrderVo(order.getId(), order.getSiteId(), order.getOrderNo(), order.getCustomerId(),
                    customer == null ? null : customer.getName(), order.getConstructionSiteId(),
                    site == null ? null : site.getName(), order.getContractId(),
                    contract == null ? null : contract.getContractNo(), order.getStrengthGrade(),
                    order.getVolume(), order.getPouringTime(), order.getSlump(), order.getPumpMethod(),
                    order.getSpecialRequirements(), order.getStatus(), order.getRemark(), order.getCreatedAt());
        }).toList();
    }

    private static final class Agg {
        private long count;
        private BigDecimal volume = BigDecimal.ZERO;

        private void add(BigDecimal value) {
            count++;
            volume = volume.add(value);
        }
    }

    private String reasonOrDefault(String reason, String defaultValue) {
        String trimmed = trimToNull(reason);
        return trimmed == null ? defaultValue : trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
