package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.dto.PaymentDtos.PaymentSaveRequest;
import com.concrete.platform.modules.m1.dto.PaymentDtos.PaymentVo;
import com.concrete.platform.modules.m1.entity.BizContract;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.entity.BizOrder;
import com.concrete.platform.modules.m1.entity.BizPaymentRecord;
import com.concrete.platform.modules.m1.repository.BizContractRepository;
import com.concrete.platform.modules.m1.repository.BizCustomerRepository;
import com.concrete.platform.modules.m1.repository.BizOrderRepository;
import com.concrete.platform.modules.m1.repository.BizPaymentRecordRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private final BizPaymentRecordRepository paymentRepository;
    private final BizCustomerRepository customerRepository;
    private final BizContractRepository contractRepository;
    private final BizOrderRepository orderRepository;
    private final M1ScopeService scopeService;

    public PaymentService(BizPaymentRecordRepository paymentRepository,
                          BizCustomerRepository customerRepository,
                          BizContractRepository contractRepository,
                          BizOrderRepository orderRepository,
                          M1ScopeService scopeService) {
        this.paymentRepository = paymentRepository;
        this.customerRepository = customerRepository;
        this.contractRepository = contractRepository;
        this.orderRepository = orderRepository;
        this.scopeService = scopeService;
    }

    public PageResult<PaymentVo> page(int page, int size, Long customerId, Long contractId,
                                      LocalDate startDate, LocalDate endDate) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizPaymentRecord> spec = (root, query, cb) -> {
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
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (contractId != null) {
                predicates.add(cb.equal(root.get("contractId"), contractId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("paymentDate"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<BizPaymentRecord> result = paymentRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "paymentDate", "id")));
        return PageResult.of(toVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public PaymentVo create(PaymentSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizCustomer customer = customerRepository.findByIdAndTenantId(request.customerId(), tenantId)
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        if (request.contractId() != null) {
            BizContract contract = contractRepository.findByIdAndTenantId(request.contractId(), tenantId)
                    .orElseThrow(() -> BizException.notFound("合同不存在"));
            scopeService.assertAccess(current, contract.getSiteId(), contract.getCreatedBy());
            if (!contract.getCustomerId().equals(customer.getId())) {
                throw BizException.badRequest("合同不属于所选客户");
            }
        }
        if (request.orderId() != null) {
            BizOrder order = orderRepository.findByIdAndTenantId(request.orderId(), tenantId)
                    .orElseThrow(() -> BizException.notFound("订单不存在"));
            scopeService.assertAccess(current, order.getSiteId(), order.getCreatedBy());
            if (!order.getCustomerId().equals(customer.getId())) {
                throw BizException.badRequest("订单不属于所选客户");
            }
        }
        BizPaymentRecord record = new BizPaymentRecord();
        record.setTenantId(tenantId);
        record.setSiteId(customer.getSiteId());
        record.setCustomerId(customer.getId());
        record.setContractId(request.contractId());
        record.setOrderId(request.orderId());
        record.setAmount(request.amount());
        record.setPaymentDate(request.paymentDate());
        record.setPaymentMethod(trimToNull(request.paymentMethod()));
        record.setReferenceNo(trimToNull(request.referenceNo()));
        record.setRemark(trimToNull(request.remark()));
        record.setCreatedBy(current.getId());
        record.setUpdatedBy(current.getId());
        paymentRepository.save(record);
        return toVoList(List.of(record)).get(0);
    }

    private List<PaymentVo> toVoList(List<BizPaymentRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, BizCustomer> customerMap = customerRepository.findAllById(
                        records.stream().map(BizPaymentRecord::getCustomerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizCustomer::getId, Function.identity()));
        List<Long> contractIds = records.stream().map(BizPaymentRecord::getContractId).filter(Objects::nonNull).distinct().toList();
        Map<Long, BizContract> contractMap = contractIds.isEmpty() ? Map.of()
                : contractRepository.findAllById(contractIds).stream()
                .collect(Collectors.toMap(BizContract::getId, Function.identity()));
        List<Long> orderIds = records.stream().map(BizPaymentRecord::getOrderId).filter(Objects::nonNull).distinct().toList();
        Map<Long, BizOrder> orderMap = orderIds.isEmpty() ? Map.of()
                : orderRepository.findAllById(orderIds).stream()
                .collect(Collectors.toMap(BizOrder::getId, Function.identity()));
        return records.stream().map(record -> {
            BizCustomer customer = customerMap.get(record.getCustomerId());
            BizContract contract = record.getContractId() == null ? null : contractMap.get(record.getContractId());
            BizOrder order = record.getOrderId() == null ? null : orderMap.get(record.getOrderId());
            return new PaymentVo(record.getId(), record.getSiteId(), record.getCustomerId(),
                    customer == null ? null : customer.getName(), record.getContractId(),
                    contract == null ? null : contract.getContractNo(), record.getOrderId(),
                    order == null ? null : order.getOrderNo(), record.getAmount(), record.getPaymentDate(),
                    record.getPaymentMethod(), record.getReferenceNo(), record.getRemark(), record.getCreatedAt());
        }).toList();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
