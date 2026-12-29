package com.concrete.platform.modules.m3.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.dto.MaterialPriceDtos.PriceSaveRequest;
import com.concrete.platform.modules.m3.dto.MaterialPriceDtos.PriceVo;
import com.concrete.platform.modules.m3.entity.MaterialPrice;
import com.concrete.platform.modules.m3.repository.MaterialPriceRepository;
import com.concrete.platform.modules.m4.repository.MaterialArchiveRepository;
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
import java.util.ArrayList;
import java.util.List;

@Service
public class MaterialPriceService {

    private final MaterialPriceRepository priceRepository;
    private final MaterialArchiveRepository materialArchiveRepository;
    private final M3ScopeService scopeService;

    public MaterialPriceService(MaterialPriceRepository priceRepository,
                                MaterialArchiveRepository materialArchiveRepository,
                                M3ScopeService scopeService) {
        this.priceRepository = priceRepository;
        this.materialArchiveRepository = materialArchiveRepository;
        this.scopeService = scopeService;
    }

    public PageResult<PriceVo> page(int page, int size, String keyword, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MaterialPrice> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                if (current.getSiteId() == null) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(cb.equal(root.get("siteId"), current.getSiteId()));
                }
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("materialName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("materialCode"), "")), pattern)
                ));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MaterialPrice> result = priceRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.ASC, "materialName")));
        return PageResult.of(result.getContent().stream().map(this::toVo).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    @Transactional
    public PriceVo create(PriceSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        String name = request.materialName().trim();
        if (priceRepository.existsByTenantIdAndSiteIdAndMaterialName(tenantId, siteId, name)) {
            throw BizException.conflict("本站点已存在同名材料单价：" + name);
        }
        // 锁定同名材料档案行，与 M4 材料改名校验串行化
        materialArchiveRepository.findForUpdateByName(tenantId, siteId, name);
        MaterialPrice price = new MaterialPrice();
        price.setTenantId(tenantId);
        price.setSiteId(siteId);
        price.setMaterialName(name);
        price.setMaterialCode(trimToNull(request.materialCode()));
        price.setMaterialType(validateType(request.materialType()));
        // 与库表 NUMERIC(14,2) 精度对齐
        price.setUnitPrice(request.unitPrice().setScale(2, RoundingMode.HALF_UP));
        price.setStatus(validateStatus(request.status()));
        price.setRemark(trimToNull(request.remark()));
        price.setCreatedBy(current.getId());
        price.setUpdatedBy(current.getId());
        priceRepository.save(price);
        return toVo(price);
    }

    @Transactional
    public PriceVo update(Long id, PriceSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        MaterialPrice price = priceRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> BizException.notFound("材料单价不存在"));
        scopeService.assertSiteAccess(current, price.getSiteId());
        String name = request.materialName().trim();
        if (priceRepository.existsByTenantIdAndSiteIdAndMaterialNameAndIdNot(tenantId, price.getSiteId(), name, id)) {
            throw BizException.conflict("本站点已存在同名材料单价：" + name);
        }
        if (request.unitPrice() == null || request.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest("参考单价不能为负数");
        }
        materialArchiveRepository.findForUpdateByName(tenantId, price.getSiteId(), name);
        price.setMaterialName(name);
        price.setMaterialCode(trimToNull(request.materialCode()));
        price.setMaterialType(validateType(request.materialType()));
        // 与库表 NUMERIC(14,2) 精度对齐
        price.setUnitPrice(request.unitPrice().setScale(2, RoundingMode.HALF_UP));
        price.setStatus(validateStatus(request.status()));
        price.setRemark(trimToNull(request.remark()));
        price.setUpdatedBy(current.getId());
        priceRepository.save(price);
        return toVo(price);
    }

    private String validateType(String type) {
        String normalized = StringUtils.hasText(type) ? type.trim().toUpperCase() : "OTHER";
        if (!M3Constants.MATERIAL_TYPES.contains(normalized)) {
            throw BizException.badRequest("无效的材料类型：" + type);
        }
        return normalized;
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private PriceVo toVo(MaterialPrice price) {
        return new PriceVo(price.getId(), price.getSiteId(), price.getMaterialName(), price.getMaterialCode(),
                price.getMaterialType(), price.getUnitPrice(), price.getStatus(), price.getRemark(),
                price.getCreatedAt(), price.getUpdatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
