package com.concrete.platform.modules.m2.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m2.dto.HandoverDtos.HandoverSaveRequest;
import com.concrete.platform.modules.m2.dto.HandoverDtos.HandoverVo;
import com.concrete.platform.modules.m2.entity.ProductionLine;
import com.concrete.platform.modules.m2.entity.ShiftHandover;
import com.concrete.platform.modules.m2.repository.ShiftHandoverRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class HandoverService {

    private final ShiftHandoverRepository handoverRepository;
    private final ProductionLineService lineService;
    private final M2ScopeService scopeService;

    public HandoverService(ShiftHandoverRepository handoverRepository,
                           ProductionLineService lineService,
                           M2ScopeService scopeService) {
        this.handoverRepository = handoverRepository;
        this.lineService = lineService;
        this.scopeService = scopeService;
    }

    public PageResult<HandoverVo> page(int page, int size, Long lineId, LocalDate startDate, LocalDate endDate) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<ShiftHandover> spec = (root, query, cb) -> {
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
            if (lineId != null) {
                predicates.add(cb.equal(root.get("lineId"), lineId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("shiftDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("shiftDate"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<ShiftHandover> result = handoverRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "shiftDate", "id")));
        List<ShiftHandover> rows = result.getContent();
        Map<Long, String> lineNameMap = new HashMap<>();
        lineService.listAccessibleLines(current).forEach(l -> lineNameMap.put(l.getId(), l.getName()));
        return PageResult.of(rows.stream().map(h -> toVo(h, lineNameMap.get(h.getLineId()))).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    @Transactional
    public HandoverVo create(HandoverSaveRequest request) {
        LoginUser current = scopeService.current();
        ProductionLine line = lineService.requireAccessibleLine(request.lineId(), current);
        if (request.outputVolume() != null && request.outputVolume().compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest("产量不能为负数");
        }
        if (request.outputTrucks() != null && request.outputTrucks() < 0) {
            throw BizException.badRequest("车次不能为负数");
        }
        ShiftHandover handover = new ShiftHandover();
        handover.setTenantId(scopeService.tenantId());
        handover.setSiteId(line.getSiteId());
        handover.setLineId(line.getId());
        handover.setShiftDate(request.shiftDate());
        handover.setShiftName(request.shiftName().trim());
        handover.setHandoverUserId(current.getId());
        handover.setHandoverUserName(StringUtils.hasText(current.getRealName()) ? current.getRealName() : current.getUsername());
        handover.setOutputVolume(request.outputVolume() == null ? BigDecimal.ZERO : request.outputVolume());
        handover.setOutputTrucks(request.outputTrucks() == null ? 0 : request.outputTrucks());
        handover.setUnfinishedSummary(trimToNull(request.unfinishedSummary()));
        handover.setRemark(trimToNull(request.remark()));
        handover.setCreatedBy(current.getId());
        handover.setUpdatedBy(current.getId());
        handoverRepository.save(handover);
        return toVo(handover, line.getName());
    }

    private HandoverVo toVo(ShiftHandover h, String lineName) {
        return new HandoverVo(h.getId(), h.getSiteId(), h.getLineId(), lineName, h.getShiftDate(), h.getShiftName(),
                h.getHandoverUserId(), h.getHandoverUserName(), h.getOutputVolume(), h.getOutputTrucks(),
                h.getUnfinishedSummary(), h.getRemark(), h.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
