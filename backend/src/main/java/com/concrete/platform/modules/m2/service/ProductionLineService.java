package com.concrete.platform.modules.m2.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m2.dto.LineDtos.LineOption;
import com.concrete.platform.modules.m2.dto.LineDtos.LineSaveRequest;
import com.concrete.platform.modules.m2.dto.LineDtos.LineVo;
import com.concrete.platform.modules.m2.dto.LineDtos.SlotRequest;
import com.concrete.platform.modules.m2.dto.LineDtos.SlotVo;
import com.concrete.platform.modules.m2.entity.ProductionLine;
import com.concrete.platform.modules.m2.entity.ProductionLineSlot;
import com.concrete.platform.modules.m2.repository.ProductionLineRepository;
import com.concrete.platform.modules.m2.repository.ProductionLineSlotRepository;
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
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ProductionLineService {

    public static final String UNIT_VOLUME = "VOLUME";
    public static final String UNIT_TRUCK = "TRUCK";
    public static final String POLICY_BLOCK = "BLOCK";
    public static final String POLICY_WARN = "WARN";
    private static final Set<String> CAPACITY_UNITS = Set.of(UNIT_VOLUME, UNIT_TRUCK);
    private static final Set<String> POLICIES = Set.of(POLICY_BLOCK, POLICY_WARN);

    private final ProductionLineRepository lineRepository;
    private final ProductionLineSlotRepository slotRepository;
    private final M2ScopeService scopeService;

    public ProductionLineService(ProductionLineRepository lineRepository,
                                 ProductionLineSlotRepository slotRepository,
                                 M2ScopeService scopeService) {
        this.lineRepository = lineRepository;
        this.slotRepository = slotRepository;
        this.scopeService = scopeService;
    }

    public PageResult<LineVo> page(int page, int size, String keyword, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<ProductionLine> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applyScope(current, root, cb, predicates);
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)
                ));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<ProductionLine> result = lineRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        List<ProductionLine> rows = result.getContent();
        Map<Long, List<ProductionLineSlot>> slotMap = new HashMap<>();
        if (!rows.isEmpty()) {
            slotRepository.findByLineIdInOrderByLineIdAscStartTimeAsc(
                            rows.stream().map(ProductionLine::getId).toList())
                    .forEach(slot -> slotMap.computeIfAbsent(slot.getLineId(), k -> new ArrayList<>()).add(slot));
        }
        return PageResult.of(rows.stream().map(l -> toVo(l, slotMap.getOrDefault(l.getId(), List.of()))).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public List<LineOption> options() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return lineRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(l -> SystemConstants.STATUS_ENABLED.equals(l.getStatus()))
                .filter(l -> canAccess(current, l))
                .map(l -> new LineOption(l.getId(), l.getSiteId(), l.getCode(), l.getName(), l.getCapacityUnit(),
                        l.getDailyCapacity(), l.getTruckVolume(), l.getOverCapacityPolicy()))
                .toList();
    }

    @Transactional
    public LineVo create(LineSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        String code = request.code().trim();
        if (lineRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("产线编码已存在");
        }
        validateRequest(request);
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        ProductionLine line = new ProductionLine();
        line.setTenantId(tenantId);
        line.setSiteId(siteId);
        line.setCode(code);
        line.setName(request.name().trim());
        line.setLineType(StringUtils.hasText(request.lineType()) ? request.lineType().trim() : "STIRRING_LINE");
        line.setCapacityUnit(request.capacityUnit().trim());
        line.setDailyCapacity(request.dailyCapacity());
        line.setTruckVolume(request.truckVolume());
        line.setOverCapacityPolicy(request.overCapacityPolicy().trim());
        line.setStatus(validateStatus(request.status()));
        line.setRemark(trimToNull(request.remark()));
        line.setCreatedBy(current.getId());
        line.setUpdatedBy(current.getId());
        lineRepository.save(line);
        List<ProductionLineSlot> slots = saveSlots(line, request.slots(), current);
        return toVo(line, slots);
    }

    @Transactional
    public LineVo update(Long id, LineSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        ProductionLine line = lineRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> BizException.notFound("产线不存在"));
        scopeService.assertAccess(current, line.getSiteId(), line.getCreatedBy());
        String code = request.code().trim();
        if (lineRepository.existsByTenantIdAndCodeAndIdNot(tenantId, code, id)) {
            throw BizException.conflict("产线编码已存在");
        }
        validateRequest(request);
        line.setCode(code);
        line.setName(request.name().trim());
        line.setLineType(StringUtils.hasText(request.lineType()) ? request.lineType().trim() : "STIRRING_LINE");
        line.setCapacityUnit(request.capacityUnit().trim());
        line.setDailyCapacity(request.dailyCapacity());
        line.setTruckVolume(request.truckVolume());
        line.setOverCapacityPolicy(request.overCapacityPolicy().trim());
        line.setStatus(validateStatus(request.status()));
        line.setRemark(trimToNull(request.remark()));
        line.setUpdatedBy(current.getId());
        lineRepository.save(line);
        List<ProductionLineSlot> slots = syncSlots(line, request.slots(), current);
        return toVo(line, slots);
    }

    public ProductionLine requireAccessibleLine(Long id, LoginUser current) {
        ProductionLine line = lineRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("产线不存在"));
        scopeService.assertAccess(current, line.getSiteId(), line.getCreatedBy());
        return line;
    }

    public List<ProductionLine> listAccessibleLines(LoginUser current) {
        long tenantId = scopeService.tenantId();
        return lineRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(l -> canAccess(current, l))
                .toList();
    }

    private List<ProductionLineSlot> saveSlots(ProductionLine line, List<SlotRequest> slotRequests, LoginUser current) {
        List<SlotRequest> sorted = sortAndValidateSlots(slotRequests);
        List<ProductionLineSlot> saved = new ArrayList<>();
        for (SlotRequest request : sorted) {
            ProductionLineSlot slot = buildSlot(line, request, current);
            slotRepository.save(slot);
            saved.add(slot);
        }
        return saved;
    }

    /**
     * 按 (start_time, end_time) 比对同步时段：保留的时间段原地更新，新增的插入、移除的删除，
     * 避免“先整批删除再插入”导致保留原时间段时触发唯一约束冲突。
     */
    private List<ProductionLineSlot> syncSlots(ProductionLine line, List<SlotRequest> slotRequests, LoginUser current) {
        List<ProductionLineSlot> existing = slotRepository.findByLineIdOrderByStartTimeAsc(line.getId());
        List<SlotRequest> sorted = sortAndValidateSlots(slotRequests);
        if (sorted.isEmpty()) {
            if (!existing.isEmpty()) {
                slotRepository.deleteAll(existing);
            }
            return List.of();
        }
        Map<String, ProductionLineSlot> existingMap = new LinkedHashMap<>();
        for (ProductionLineSlot slot : existing) {
            existingMap.put(slotKey(slot.getStartTime(), slot.getEndTime()), slot);
        }
        List<ProductionLineSlot> result = new ArrayList<>();
        Set<Long> keptIds = new HashSet<>();
        for (SlotRequest request : sorted) {
            String key = slotKey(request.startTime(), request.endTime());
            ProductionLineSlot matched = existingMap.get(key);
            if (matched != null) {
                matched.setCapacity(request.capacity());
                matched.setRemark(trimToNull(request.remark()));
                matched.setUpdatedBy(current.getId());
                slotRepository.save(matched);
                keptIds.add(matched.getId());
                result.add(matched);
            } else {
                ProductionLineSlot created = buildSlot(line, request, current);
                slotRepository.save(created);
                result.add(created);
            }
        }
        for (ProductionLineSlot slot : existing) {
            if (!keptIds.contains(slot.getId())) {
                slotRepository.delete(slot);
            }
        }
        return result;
    }

    private List<SlotRequest> sortAndValidateSlots(List<SlotRequest> slotRequests) {
        if (slotRequests == null || slotRequests.isEmpty()) {
            return List.of();
        }
        List<SlotRequest> sorted = slotRequests.stream()
                .sorted(Comparator.comparing(SlotRequest::startTime))
                .toList();
        String previousEnd = null;
        for (SlotRequest request : sorted) {
            LocalTime start = LocalTime.parse(request.startTime());
            LocalTime end = LocalTime.parse(request.endTime());
            if (!start.isBefore(end)) {
                throw BizException.badRequest("时段开始时间必须早于结束时间：" + request.startTime() + "-" + request.endTime());
            }
            if (previousEnd != null && start.isBefore(LocalTime.parse(previousEnd))) {
                throw BizException.badRequest("时段产能时间段不能重叠：" + request.startTime());
            }
            if (request.capacity() == null || request.capacity().compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("时段产能必须大于 0");
            }
            previousEnd = request.endTime();
        }
        return sorted;
    }

    private ProductionLineSlot buildSlot(ProductionLine line, SlotRequest request, LoginUser current) {
        ProductionLineSlot slot = new ProductionLineSlot();
        slot.setTenantId(line.getTenantId());
        slot.setLineId(line.getId());
        slot.setStartTime(request.startTime());
        slot.setEndTime(request.endTime());
        slot.setCapacity(request.capacity());
        slot.setRemark(trimToNull(request.remark()));
        slot.setCreatedBy(current.getId());
        slot.setUpdatedBy(current.getId());
        return slot;
    }

    private String slotKey(String startTime, String endTime) {
        return startTime + "-" + endTime;
    }

    private void validateRequest(LineSaveRequest request) {
        String unit = request.capacityUnit() == null ? "" : request.capacityUnit().trim();
        if (!CAPACITY_UNITS.contains(unit)) {
            throw BizException.badRequest("产能单位仅支持 VOLUME（方量）/ TRUCK（车次）");
        }
        String policy = request.overCapacityPolicy() == null ? "" : request.overCapacityPolicy().trim();
        if (!POLICIES.contains(policy)) {
            throw BizException.badRequest("超产能策略仅支持 BLOCK（阻止）/ WARN（提示）");
        }
        if (request.dailyCapacity() == null || request.dailyCapacity().compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("每日产能必须大于 0");
        }
        if (request.truckVolume() == null || request.truckVolume().compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("单车方量必须大于 0");
        }
        if (request.slots() != null) {
            for (SlotRequest slot : request.slots()) {
                if (slot.capacity() == null || slot.capacity().compareTo(BigDecimal.ZERO) <= 0) {
                    throw BizException.badRequest("时段产能必须大于 0");
                }
            }
        }
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private void applyScope(LoginUser current, jakarta.persistence.criteria.Root<ProductionLine> root,
                            jakarta.persistence.criteria.CriteriaBuilder cb, List<Predicate> predicates) {
        if (current.isAllScope()) {
            return;
        }
        // 产线属于站点级基础配置，SITE 与 SELF 数据范围均按站点隔离
        if (current.getSiteId() == null) {
            predicates.add(cb.disjunction());
        } else {
            predicates.add(cb.equal(root.get("siteId"), current.getSiteId()));
        }
    }

    private boolean canAccess(LoginUser current, ProductionLine line) {
        if (current.isAllScope()) {
            return true;
        }
        return current.getSiteId() != null && current.getSiteId().equals(line.getSiteId());
    }

    private LineVo toVo(ProductionLine line, List<ProductionLineSlot> slots) {
        List<SlotVo> slotVos = slots.stream()
                .sorted(Comparator.comparing(ProductionLineSlot::getStartTime))
                .map(s -> new SlotVo(s.getId(), s.getStartTime(), s.getEndTime(), s.getCapacity(), s.getRemark()))
                .toList();
        return new LineVo(line.getId(), line.getSiteId(), line.getCode(), line.getName(), line.getLineType(),
                line.getCapacityUnit(), line.getDailyCapacity(), line.getTruckVolume(),
                line.getOverCapacityPolicy(), line.getStatus(), line.getRemark(), slotVos, line.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
