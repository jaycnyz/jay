package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.dto.ContractDtos.AdjustmentVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractDetailVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractSaveRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractUpdateRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.PriceAdjustmentRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.PriceItemRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.PriceItemVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.PriceVersionVo;
import com.concrete.platform.modules.m1.entity.BizContract;
import com.concrete.platform.modules.m1.entity.BizContractPriceItem;
import com.concrete.platform.modules.m1.entity.BizContractPriceVersion;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.entity.BizPriceAdjustment;
import com.concrete.platform.modules.m1.repository.BizContractPriceItemRepository;
import com.concrete.platform.modules.m1.repository.BizContractPriceVersionRepository;
import com.concrete.platform.modules.m1.repository.BizContractRepository;
import com.concrete.platform.modules.m1.repository.BizCustomerRepository;
import com.concrete.platform.modules.m1.repository.BizPriceAdjustmentRepository;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ContractService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_TERMINATED = "TERMINATED";
    private static final String VERSION_DRAFT = "DRAFT";
    private static final String VERSION_EFFECTIVE = "EFFECTIVE";
    private static final String VERSION_EXPIRED = "EXPIRED";

    private final BizContractRepository contractRepository;
    private final BizContractPriceVersionRepository versionRepository;
    private final BizContractPriceItemRepository itemRepository;
    private final BizPriceAdjustmentRepository adjustmentRepository;
    private final BizCustomerRepository customerRepository;
    private final M1ScopeService scopeService;

    public ContractService(BizContractRepository contractRepository,
                           BizContractPriceVersionRepository versionRepository,
                           BizContractPriceItemRepository itemRepository,
                           BizPriceAdjustmentRepository adjustmentRepository,
                           BizCustomerRepository customerRepository,
                           M1ScopeService scopeService) {
        this.contractRepository = contractRepository;
        this.versionRepository = versionRepository;
        this.itemRepository = itemRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.customerRepository = customerRepository;
        this.scopeService = scopeService;
    }

    public PageResult<ContractVo> page(int page, int size, String keyword, Long customerId, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizContract> spec = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("contractNo")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)
                ));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<BizContract> result = contractRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        List<BizContract> rows = result.getContent();
        Map<Long, BizCustomer> customerMap = customerRepository.findAllById(
                        rows.stream().map(BizContract::getCustomerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizCustomer::getId, Function.identity()));
        return PageResult.of(rows.stream().map(c -> toVo(c, customerMap.get(c.getCustomerId()))).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public ContractDetailVo detail(Long id) {
        LoginUser current = scopeService.current();
        BizContract contract = findContract(id, current);
        BizCustomer customer = customerRepository.findByIdAndTenantId(contract.getCustomerId(), scopeService.tenantId())
                .orElse(null);
        List<BizContractPriceVersion> versions = versionRepository.findByContractIdOrderByVersionNoDesc(id);
        Map<Long, List<BizContractPriceItem>> itemMap = new HashMap<>();
        if (!versions.isEmpty()) {
            itemRepository.findByVersionIdInOrderByVersionIdAscIdAsc(
                            versions.stream().map(BizContractPriceVersion::getId).toList())
                    .forEach(item -> itemMap.computeIfAbsent(item.getVersionId(), k -> new ArrayList<>()).add(item));
        }
        List<PriceVersionVo> versionVos = versions.stream()
                .map(v -> new PriceVersionVo(v.getId(), v.getVersionNo(), v.getEffectiveFrom(), v.getEffectiveTo(),
                        v.getStatus(), v.getChangeType(), v.getAdjustmentId(), v.getRemark(), v.getCreatedAt(),
                        itemMap.getOrDefault(v.getId(), List.of()).stream()
                                .map(i -> new PriceItemVo(i.getId(), i.getStrengthGrade(), i.getUnitPrice(), i.getRemark()))
                                .toList()))
                .toList();
        List<AdjustmentVo> adjustments = adjustmentRepository.findByContractIdOrderByIdDesc(id).stream()
                .map(a -> new AdjustmentVo(a.getId(), a.getAdjustmentNo(), a.getEffectiveDate(), a.getReason(),
                        a.getRemark(), a.getCreatedAt()))
                .toList();
        return new ContractDetailVo(toVo(contract, customer), versionVos, adjustments);
    }

    @Transactional
    public ContractDetailVo create(ContractSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizCustomer customer = customerRepository.findByIdAndTenantId(request.customerId(), tenantId)
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        if (!SystemConstants.STATUS_ENABLED.equals(customer.getStatus())) {
            throw BizException.badRequest("客户已停用");
        }
        String contractNo = request.contractNo().trim();
        if (contractRepository.existsByTenantIdAndContractNo(tenantId, contractNo)) {
            throw BizException.conflict("合同编号已存在");
        }
        validateDates(request.startDate(), request.endDate());
        Map<String, PriceItemRequest> priceMap = normalizePriceItems(request.initialPrices());

        BizContract contract = new BizContract();
        contract.setTenantId(tenantId);
        contract.setSiteId(customer.getSiteId());
        contract.setCustomerId(customer.getId());
        contract.setContractNo(contractNo);
        contract.setName(request.name().trim());
        contract.setTotalVolume(request.totalVolume());
        contract.setSettlementMethod(trimToNull(request.settlementMethod()));
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setStatus(STATUS_DRAFT);
        contract.setRemark(trimToNull(request.remark()));
        contract.setCreatedBy(current.getId());
        contract.setUpdatedBy(current.getId());
        contractRepository.save(contract);

        BizContractPriceVersion version = new BizContractPriceVersion();
        version.setTenantId(tenantId);
        version.setContractId(contract.getId());
        version.setVersionNo(1);
        version.setEffectiveFrom(request.startDate());
        version.setEffectiveTo(request.endDate());
        version.setStatus(VERSION_DRAFT);
        version.setChangeType("INITIAL");
        version.setRemark("初始价格版本");
        version.setCreatedBy(current.getId());
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        savePriceItems(version.getId(), tenantId, priceMap, current.getId());
        return detail(contract.getId());
    }

    @Transactional
    public ContractDetailVo update(Long id, ContractUpdateRequest request) {
        LoginUser current = scopeService.current();
        BizContract contract = findContract(id, current);
        if (STATUS_TERMINATED.equals(contract.getStatus())) {
            throw BizException.badRequest("合同已失效，不可编辑");
        }
        validateDates(request.startDate(), request.endDate());
        contract.setName(request.name().trim());
        contract.setTotalVolume(request.totalVolume());
        contract.setSettlementMethod(trimToNull(request.settlementMethod()));
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setRemark(trimToNull(request.remark()));
        contract.setUpdatedBy(current.getId());
        contractRepository.save(contract);
        return detail(id);
    }

    @Transactional
    public ContractDetailVo activate(Long id) {
        LoginUser current = scopeService.current();
        BizContract contract = findContract(id, current);
        if (STATUS_ACTIVE.equals(contract.getStatus())) {
            throw BizException.badRequest("合同已生效");
        }
        if (STATUS_TERMINATED.equals(contract.getStatus())) {
            throw BizException.badRequest("合同已失效，不可重新生效");
        }
        contract.setStatus(STATUS_ACTIVE);
        contract.setUpdatedBy(current.getId());
        contractRepository.save(contract);
        BizContractPriceVersion latest = versionRepository.findFirstByContractIdOrderByVersionNoDesc(id).orElse(null);
        if (latest != null && VERSION_DRAFT.equals(latest.getStatus())) {
            latest.setStatus(VERSION_EFFECTIVE);
            if (latest.getEffectiveFrom() == null) {
                latest.setEffectiveFrom(contract.getStartDate() == null ? LocalDate.now() : contract.getStartDate());
            }
            if (latest.getEffectiveTo() == null) {
                latest.setEffectiveTo(contract.getEndDate());
            }
            latest.setUpdatedBy(current.getId());
            versionRepository.save(latest);
        }
        return detail(id);
    }

    @Transactional
    public ContractDetailVo invalidate(Long id) {
        LoginUser current = scopeService.current();
        BizContract contract = findContract(id, current);
        if (STATUS_TERMINATED.equals(contract.getStatus())) {
            throw BizException.badRequest("合同已失效");
        }
        contract.setStatus(STATUS_TERMINATED);
        contract.setUpdatedBy(current.getId());
        contractRepository.save(contract);
        LocalDate today = LocalDate.now();
        List<BizContractPriceVersion> versions = versionRepository.findByContractIdOrderByVersionNoDesc(id);
        for (BizContractPriceVersion version : versions) {
            if (VERSION_EFFECTIVE.equals(version.getStatus())) {
                version.setStatus(VERSION_EXPIRED);
                if (version.getEffectiveTo() == null || version.getEffectiveTo().isAfter(today)) {
                    version.setEffectiveTo(today);
                }
                version.setUpdatedBy(current.getId());
                versionRepository.save(version);
            }
        }
        return detail(id);
    }

    @Transactional
    public ContractDetailVo priceAdjust(Long id, PriceAdjustmentRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizContract contract = findContract(id, current);
        if (!STATUS_ACTIVE.equals(contract.getStatus())) {
            throw BizException.badRequest("仅生效中的合同可以调价");
        }
        BizContractPriceVersion latest = versionRepository.findFirstByContractIdOrderByVersionNoDesc(id)
                .orElseThrow(() -> BizException.badRequest("合同缺少价格版本"));
        LocalDate effectiveDate = request.effectiveDate();
        if (latest.getEffectiveFrom() != null && !effectiveDate.isAfter(latest.getEffectiveFrom())) {
            throw BizException.badRequest("调价生效日期必须晚于当前价格版本生效日期");
        }
        Map<String, PriceItemRequest> newPrices = normalizePriceItems(request.items());

        String adjustmentNo = trimToNull(request.adjustmentNo());
        int nextVersionNo = latest.getVersionNo() + 1;
        if (adjustmentNo == null) {
            adjustmentNo = "ADJ-" + contract.getContractNo() + "-" + nextVersionNo;
        }
        if (adjustmentRepository.existsByTenantIdAndAdjustmentNo(tenantId, adjustmentNo)) {
            throw BizException.conflict("调价单号已存在");
        }

        BizPriceAdjustment adjustment = new BizPriceAdjustment();
        adjustment.setTenantId(tenantId);
        adjustment.setSiteId(contract.getSiteId());
        adjustment.setContractId(contract.getId());
        adjustment.setAdjustmentNo(adjustmentNo);
        adjustment.setEffectiveDate(effectiveDate);
        adjustment.setReason(trimToNull(request.reason()));
        adjustment.setRemark(trimToNull(request.remark()));
        adjustment.setCreatedBy(current.getId());
        adjustment.setUpdatedBy(current.getId());
        adjustmentRepository.save(adjustment);

        if (VERSION_EFFECTIVE.equals(latest.getStatus())) {
            latest.setStatus(VERSION_EXPIRED);
            latest.setEffectiveTo(effectiveDate.minusDays(1));
            latest.setUpdatedBy(current.getId());
            versionRepository.save(latest);
        }

        // 合并上一版本价格：调价单中出现的强度等级使用新单价，其余沿用上一版本
        List<BizContractPriceItem> previousItems = itemRepository.findByVersionIdOrderByIdAsc(latest.getId());
        Map<String, PriceItemRequest> merged = new LinkedHashMap<>();
        for (BizContractPriceItem item : previousItems) {
            merged.put(item.getStrengthGrade(), new PriceItemRequest(item.getStrengthGrade(), item.getUnitPrice(),
                    item.getRemark()));
        }
        merged.putAll(newPrices);

        BizContractPriceVersion version = new BizContractPriceVersion();
        version.setTenantId(tenantId);
        version.setContractId(contract.getId());
        version.setVersionNo(nextVersionNo);
        version.setEffectiveFrom(effectiveDate);
        version.setEffectiveTo(contract.getEndDate());
        version.setStatus(VERSION_EFFECTIVE);
        version.setChangeType("ADJUSTMENT");
        version.setAdjustmentId(adjustment.getId());
        version.setRemark(trimToNull(request.reason()));
        version.setCreatedBy(current.getId());
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        savePriceItems(version.getId(), tenantId, merged, current.getId());
        return detail(id);
    }

    private BizContract findContract(Long id, LoginUser current) {
        BizContract contract = contractRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("合同不存在"));
        scopeService.assertAccess(current, contract.getSiteId(), contract.getCreatedBy());
        return contract;
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw BizException.badRequest("合同结束日期不能早于开始日期");
        }
    }

    private Map<String, PriceItemRequest> normalizePriceItems(List<PriceItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw BizException.badRequest("至少需要一条强度等级单价");
        }
        Map<String, PriceItemRequest> result = new LinkedHashMap<>();
        for (PriceItemRequest item : items) {
            String grade = item.strengthGrade() == null ? "" : item.strengthGrade().trim();
            if (grade.isEmpty()) {
                throw BizException.badRequest("强度等级不能为空");
            }
            if (item.unitPrice() == null || item.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw BizException.badRequest("单价不能为负数");
            }
            if (result.containsKey(grade)) {
                throw BizException.badRequest("强度等级不能重复：" + grade);
            }
            result.put(grade, new PriceItemRequest(grade, item.unitPrice(), trimToNull(item.remark())));
        }
        return result;
    }

    private void savePriceItems(Long versionId, long tenantId, Map<String, PriceItemRequest> items, Long operatorId) {
        for (PriceItemRequest item : items.values()) {
            BizContractPriceItem entity = new BizContractPriceItem();
            entity.setTenantId(tenantId);
            entity.setVersionId(versionId);
            entity.setStrengthGrade(item.strengthGrade());
            entity.setUnitPrice(item.unitPrice());
            entity.setRemark(item.remark());
            entity.setCreatedBy(operatorId);
            entity.setUpdatedBy(operatorId);
            itemRepository.save(entity);
        }
    }

    private ContractVo toVo(BizContract contract, BizCustomer customer) {
        return new ContractVo(contract.getId(), contract.getSiteId(), contract.getCustomerId(),
                customer == null ? null : customer.getName(), contract.getContractNo(), contract.getName(),
                contract.getTotalVolume(), contract.getSettlementMethod(), contract.getStartDate(),
                contract.getEndDate(), contract.getStatus(), contract.getRemark(), contract.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
