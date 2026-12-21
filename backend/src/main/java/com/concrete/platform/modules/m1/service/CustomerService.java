package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerOption;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerSaveRequest;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerVo;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.repository.BizCustomerRepository;
import com.concrete.platform.modules.system.SystemConstants;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
public class CustomerService {

    private final BizCustomerRepository customerRepository;
    private final M1ScopeService scopeService;

    public CustomerService(BizCustomerRepository customerRepository, M1ScopeService scopeService) {
        this.customerRepository = customerRepository;
        this.scopeService = scopeService;
    }

    public PageResult<CustomerVo> page(int page, int size, String keyword, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizCustomer> spec = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("contactName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("contactPhone"), "")), pattern)
                ));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<BizCustomer> result = customerRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result.getContent().stream().map(this::toVo).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public List<CustomerOption> options() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return customerRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(c -> SystemConstants.STATUS_ENABLED.equals(c.getStatus()))
                .filter(c -> canAccess(current, c))
                .map(c -> new CustomerOption(c.getId(), c.getCode(), c.getName()))
                .toList();
    }

    @Transactional
    public CustomerVo create(CustomerSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        String code = request.code().trim();
        if (customerRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("客户编码已存在");
        }
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        BizCustomer customer = new BizCustomer();
        customer.setTenantId(tenantId);
        customer.setSiteId(siteId);
        customer.setCode(code);
        customer.setName(request.name().trim());
        customer.setContactName(trimToNull(request.contactName()));
        customer.setContactPhone(trimToNull(request.contactPhone()));
        customer.setSettlementMethod(trimToNull(request.settlementMethod()));
        customer.setStatus(validateStatus(request.status()));
        customer.setRemark(trimToNull(request.remark()));
        customer.setCreatedBy(current.getId());
        customer.setUpdatedBy(current.getId());
        customerRepository.save(customer);
        return toVo(customer);
    }

    @Transactional
    public CustomerVo update(Long id, CustomerSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizCustomer customer = customerRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        String code = request.code().trim();
        if (customerRepository.existsByTenantIdAndCodeAndIdNot(tenantId, code, id)) {
            throw BizException.conflict("客户编码已存在");
        }
        customer.setCode(code);
        customer.setName(request.name().trim());
        customer.setContactName(trimToNull(request.contactName()));
        customer.setContactPhone(trimToNull(request.contactPhone()));
        customer.setSettlementMethod(trimToNull(request.settlementMethod()));
        customer.setStatus(validateStatus(request.status()));
        customer.setRemark(trimToNull(request.remark()));
        customer.setUpdatedBy(current.getId());
        customerRepository.save(customer);
        return toVo(customer);
    }

    public BizCustomer requireAccessibleCustomer(Long id, LoginUser current) {
        BizCustomer customer = customerRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        return customer;
    }

    private boolean canAccess(LoginUser current, BizCustomer customer) {
        if (current.isAllScope()) {
            return true;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
            return current.getSiteId() != null && current.getSiteId().equals(customer.getSiteId());
        }
        return current.getId().equals(customer.getCreatedBy());
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private CustomerVo toVo(BizCustomer customer) {
        return new CustomerVo(customer.getId(), customer.getSiteId(), customer.getCode(), customer.getName(),
                customer.getContactName(), customer.getContactPhone(), customer.getSettlementMethod(),
                customer.getStatus(), customer.getRemark(), customer.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
