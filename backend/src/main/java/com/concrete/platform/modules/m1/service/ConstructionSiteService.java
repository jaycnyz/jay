package com.concrete.platform.modules.m1.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteOption;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteSaveRequest;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteVo;
import com.concrete.platform.modules.m1.entity.BizConstructionSite;
import com.concrete.platform.modules.m1.entity.BizCustomer;
import com.concrete.platform.modules.m1.repository.BizConstructionSiteRepository;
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
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ConstructionSiteService {

    private final BizConstructionSiteRepository siteRepository;
    private final BizCustomerRepository customerRepository;
    private final M1ScopeService scopeService;

    public ConstructionSiteService(BizConstructionSiteRepository siteRepository,
                                   BizCustomerRepository customerRepository,
                                   M1ScopeService scopeService) {
        this.siteRepository = siteRepository;
        this.customerRepository = customerRepository;
        this.scopeService = scopeService;
    }

    public PageResult<ConstructionSiteVo> page(int page, int size, String keyword, Long customerId, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<BizConstructionSite> spec = (root, query, cb) -> {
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
                        cb.like(cb.lower(cb.coalesce(root.get("address"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("contactName"), "")), pattern)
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
        Page<BizConstructionSite> result = siteRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        List<BizConstructionSite> rows = result.getContent();
        Map<Long, BizCustomer> customerMap = customerRepository.findAllById(
                        rows.stream().map(BizConstructionSite::getCustomerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizCustomer::getId, Function.identity()));
        return PageResult.of(rows.stream().map(s -> toVo(s, customerMap.get(s.getCustomerId()))).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public List<ConstructionSiteOption> options(Long customerId) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return siteRepository.findAll().stream()
                .filter(s -> tenantId == s.getTenantId())
                .filter(s -> SystemConstants.STATUS_ENABLED.equals(s.getStatus()))
                .filter(s -> customerId == null || customerId.equals(s.getCustomerId()))
                .filter(s -> canAccess(current, s))
                .map(s -> new ConstructionSiteOption(s.getId(), s.getCustomerId(), s.getCode(), s.getName(), s.getAddress()))
                .toList();
    }

    @Transactional
    public ConstructionSiteVo create(ConstructionSiteSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizCustomer customer = requireCustomer(request.customerId(), current);
        String code = request.code().trim();
        if (siteRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("工地编码已存在");
        }
        BizConstructionSite site = new BizConstructionSite();
        site.setTenantId(tenantId);
        site.setSiteId(customer.getSiteId());
        site.setCustomerId(customer.getId());
        site.setCode(code);
        site.setName(request.name().trim());
        site.setAddress(trimToNull(request.address()));
        site.setContactName(trimToNull(request.contactName()));
        site.setContactPhone(trimToNull(request.contactPhone()));
        site.setPouringConditions(trimToNull(request.pouringConditions()));
        site.setStatus(validateStatus(request.status()));
        site.setRemark(trimToNull(request.remark()));
        site.setCreatedBy(current.getId());
        site.setUpdatedBy(current.getId());
        siteRepository.save(site);
        return toVo(site, customer);
    }

    @Transactional
    public ConstructionSiteVo update(Long id, ConstructionSiteSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        BizConstructionSite site = siteRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> BizException.notFound("工地不存在"));
        scopeService.assertAccess(current, site.getSiteId(), site.getCreatedBy());
        BizCustomer customer = requireCustomer(request.customerId(), current);
        String code = request.code().trim();
        if (siteRepository.existsByTenantIdAndCodeAndIdNot(tenantId, code, id)) {
            throw BizException.conflict("工地编码已存在");
        }
        site.setCustomerId(customer.getId());
        site.setSiteId(customer.getSiteId());
        site.setCode(code);
        site.setName(request.name().trim());
        site.setAddress(trimToNull(request.address()));
        site.setContactName(trimToNull(request.contactName()));
        site.setContactPhone(trimToNull(request.contactPhone()));
        site.setPouringConditions(trimToNull(request.pouringConditions()));
        site.setStatus(validateStatus(request.status()));
        site.setRemark(trimToNull(request.remark()));
        site.setUpdatedBy(current.getId());
        siteRepository.save(site);
        return toVo(site, customer);
    }

    public BizConstructionSite requireAccessibleSite(Long id, LoginUser current) {
        BizConstructionSite site = siteRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("工地不存在"));
        scopeService.assertAccess(current, site.getSiteId(), site.getCreatedBy());
        return site;
    }

    private BizCustomer requireCustomer(Long customerId, LoginUser current) {
        BizCustomer customer = customerRepository.findByIdAndTenantId(customerId, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("客户不存在"));
        scopeService.assertAccess(current, customer.getSiteId(), customer.getCreatedBy());
        return customer;
    }

    private boolean canAccess(LoginUser current, BizConstructionSite site) {
        if (current.isAllScope()) {
            return true;
        }
        if (LoginUser.SCOPE_SITE.equals(current.getDataScope())) {
            return current.getSiteId() != null && current.getSiteId().equals(site.getSiteId());
        }
        return current.getId().equals(site.getCreatedBy());
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private ConstructionSiteVo toVo(BizConstructionSite site, BizCustomer customer) {
        return new ConstructionSiteVo(site.getId(), site.getSiteId(), site.getCustomerId(),
                customer == null ? null : customer.getName(), site.getCode(), site.getName(), site.getAddress(),
                site.getContactName(), site.getContactPhone(), site.getPouringConditions(), site.getStatus(),
                site.getRemark(), site.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
