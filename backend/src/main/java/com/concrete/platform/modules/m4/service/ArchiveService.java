package com.concrete.platform.modules.m4.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.repository.MaterialPriceRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeItemRepository;
import com.concrete.platform.modules.m3.service.M3Constants;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialOption;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialSaveRequest;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialVo;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierOption;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierSaveRequest;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierVo;
import com.concrete.platform.modules.m4.entity.MaterialArchive;
import com.concrete.platform.modules.m4.entity.Supplier;
import com.concrete.platform.modules.m4.repository.InventoryStockRepository;
import com.concrete.platform.modules.m4.repository.MaterialArchiveRepository;
import com.concrete.platform.modules.m4.repository.MaterialBatchRepository;
import com.concrete.platform.modules.m4.repository.MaterialIssueRepository;
import com.concrete.platform.modules.m4.repository.MaterialReturnRepository;
import com.concrete.platform.modules.m4.repository.PurchaseOrderRepository;
import com.concrete.platform.modules.m4.repository.StockLedgerRepository;
import com.concrete.platform.modules.m4.repository.StocktakeRepository;
import com.concrete.platform.modules.m4.repository.SupplierRepository;
import com.concrete.platform.modules.m4.repository.WeighRecordRepository;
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
import java.util.ArrayList;
import java.util.List;

@Service
public class ArchiveService {

    private final SupplierRepository supplierRepository;
    private final MaterialArchiveRepository materialRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final WeighRecordRepository weighRecordRepository;
    private final MaterialBatchRepository batchRepository;
    private final InventoryStockRepository stockRepository;
    private final StockLedgerRepository ledgerRepository;
    private final MaterialIssueRepository issueRepository;
    private final StocktakeRepository stocktakeRepository;
    private final MaterialReturnRepository returnRepository;
    private final MixRecipeItemRepository recipeItemRepository;
    private final MaterialPriceRepository materialPriceRepository;
    private final M4ScopeService scopeService;

    public ArchiveService(SupplierRepository supplierRepository,
                          MaterialArchiveRepository materialRepository,
                          PurchaseOrderRepository purchaseOrderRepository,
                          WeighRecordRepository weighRecordRepository,
                          MaterialBatchRepository batchRepository,
                          InventoryStockRepository stockRepository,
                          StockLedgerRepository ledgerRepository,
                          MaterialIssueRepository issueRepository,
                          StocktakeRepository stocktakeRepository,
                          MaterialReturnRepository returnRepository,
                          MixRecipeItemRepository recipeItemRepository,
                          MaterialPriceRepository materialPriceRepository,
                          M4ScopeService scopeService) {
        this.supplierRepository = supplierRepository;
        this.materialRepository = materialRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.weighRecordRepository = weighRecordRepository;
        this.batchRepository = batchRepository;
        this.stockRepository = stockRepository;
        this.ledgerRepository = ledgerRepository;
        this.issueRepository = issueRepository;
        this.stocktakeRepository = stocktakeRepository;
        this.returnRepository = returnRepository;
        this.recipeItemRepository = recipeItemRepository;
        this.materialPriceRepository = materialPriceRepository;
        this.scopeService = scopeService;
    }

    public PageResult<SupplierVo> supplierPage(int page, int size, String keyword, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<Supplier> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Supplier> result = supplierRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result.getContent().stream().map(this::toSupplierVo).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public List<SupplierOption> supplierOptions() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return supplierRepository.findAll().stream()
                .filter(s -> tenantId == s.getTenantId())
                .filter(s -> SystemConstants.STATUS_ENABLED.equals(s.getStatus()))
                .filter(s -> scopeService.canAccess(current, s.getSiteId()))
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .map(s -> new SupplierOption(s.getId(), s.getCode(), s.getName()))
                .toList();
    }

    @Transactional
    public SupplierVo createSupplier(SupplierSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        String code = request.code().trim();
        if (supplierRepository.existsByTenantIdAndSiteIdAndCode(tenantId, siteId, code)) {
            throw BizException.conflict("供应商编码已存在");
        }
        Supplier supplier = new Supplier();
        supplier.setTenantId(tenantId);
        supplier.setSiteId(siteId);
        supplier.setCode(code);
        supplier.setName(request.name().trim());
        supplier.setContactName(trimToNull(request.contactName()));
        supplier.setContactPhone(trimToNull(request.contactPhone()));
        supplier.setAddress(trimToNull(request.address()));
        supplier.setStatus(validateStatus(request.status()));
        supplier.setRemark(trimToNull(request.remark()));
        supplier.setCreatedBy(current.getId());
        supplier.setUpdatedBy(current.getId());
        supplierRepository.save(supplier);
        return toSupplierVo(supplier);
    }

    @Transactional
    public SupplierVo updateSupplier(Long id, SupplierSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Supplier supplier = requireSupplier(id, current);
        String code = request.code().trim();
        if (supplierRepository.existsByTenantIdAndSiteIdAndCodeAndIdNot(tenantId, supplier.getSiteId(), code, id)) {
            throw BizException.conflict("供应商编码已存在");
        }
        supplier.setCode(code);
        supplier.setName(request.name().trim());
        supplier.setContactName(trimToNull(request.contactName()));
        supplier.setContactPhone(trimToNull(request.contactPhone()));
        supplier.setAddress(trimToNull(request.address()));
        supplier.setStatus(validateStatus(request.status()));
        supplier.setRemark(trimToNull(request.remark()));
        supplier.setUpdatedBy(current.getId());
        supplierRepository.save(supplier);
        return toSupplierVo(supplier);
    }

    public PageResult<MaterialVo> materialPage(int page, int size, String keyword, String materialType, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MaterialArchive> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("materialName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("materialCode"), "")), pattern)));
            }
            if (StringUtils.hasText(materialType)) {
                predicates.add(cb.equal(root.get("materialType"), materialType.trim().toUpperCase()));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MaterialArchive> result = materialRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result.getContent().stream().map(this::toMaterialVo).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public List<MaterialOption> materialOptions() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return materialRepository.findAll().stream()
                .filter(m -> tenantId == m.getTenantId())
                .filter(m -> SystemConstants.STATUS_ENABLED.equals(m.getStatus()))
                .filter(m -> scopeService.canAccess(current, m.getSiteId()))
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .map(m -> new MaterialOption(m.getId(), m.getMaterialName(), m.getMaterialCode(), m.getUnit(),
                        m.getMaterialType(), m.getSafetyStock()))
                .toList();
    }

    @Transactional
    public MaterialVo createMaterial(MaterialSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        String name = request.materialName().trim();
        if (materialRepository.existsByTenantIdAndSiteIdAndMaterialName(tenantId, siteId, name)) {
            throw BizException.conflict("本站点已存在同名材料档案：" + name);
        }
        MaterialArchive material = new MaterialArchive();
        material.setTenantId(tenantId);
        material.setSiteId(siteId);
        material.setMaterialName(name);
        material.setMaterialCode(trimToNull(request.materialCode()));
        material.setUnit(StringUtils.hasText(request.unit()) ? request.unit().trim() : "吨");
        material.setMaterialType(validateMaterialType(request.materialType()));
        material.setSafetyStock(request.safetyStock() == null ? BigDecimal.ZERO : request.safetyStock());
        material.setStatus(validateStatus(request.status()));
        material.setRemark(trimToNull(request.remark()));
        material.setCreatedBy(current.getId());
        material.setUpdatedBy(current.getId());
        materialRepository.save(material);
        return toMaterialVo(material);
    }

    @Transactional
    public MaterialVo updateMaterial(Long id, MaterialSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        // 锁定材料行后再做引用校验与更新，与引用创建路径串行化，消除 TOCTOU 并发窗口
        MaterialArchive material = requireMaterialForUpdate(id, current);
        String name = request.materialName().trim();
        String newUnit = StringUtils.hasText(request.unit()) ? request.unit().trim() : "吨";
        if (materialRepository.existsByTenantIdAndSiteIdAndMaterialNameAndIdNot(tenantId, material.getSiteId(), name, id)) {
            throw BizException.conflict("本站点已存在同名材料档案：" + name);
        }
        // 改名引用一致性：M3 配方明细/材料单价按材料名称引用，改名会导致历史配方与单价失配，存在引用时禁止改名
        if (!name.equals(material.getMaterialName()) && isReferencedByName(tenantId, material)) {
            throw BizException.badRequest("材料已被 M3 配方或材料单价引用，不能修改材料名称");
        }
        // 改单位引用一致性：已有业务单据/库存或 M3 引用时数量口径与倒冲换算会失真，禁止修改计量单位
        if (!newUnit.equals(material.getUnit())
                && (hasBusinessReferences(tenantId, id) || isReferencedByName(tenantId, material))) {
            throw BizException.badRequest("材料已有业务单据、库存或 M3 引用，不能修改计量单位");
        }
        material.setMaterialName(name);
        material.setMaterialCode(trimToNull(request.materialCode()));
        material.setUnit(newUnit);
        material.setMaterialType(validateMaterialType(request.materialType()));
        material.setSafetyStock(request.safetyStock() == null ? BigDecimal.ZERO : request.safetyStock());
        material.setStatus(validateStatus(request.status()));
        material.setRemark(trimToNull(request.remark()));
        material.setUpdatedBy(current.getId());
        materialRepository.save(material);
        return toMaterialVo(material);
    }

    private boolean isReferencedByName(long tenantId, MaterialArchive material) {
        return recipeItemRepository.countBySiteAndMaterialName(tenantId, material.getSiteId(),
                material.getMaterialName()) > 0
                || materialPriceRepository.existsByTenantIdAndSiteIdAndMaterialName(tenantId, material.getSiteId(),
                material.getMaterialName());
    }

    private boolean hasBusinessReferences(long tenantId, Long materialId) {
        return purchaseOrderRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || weighRecordRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || batchRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || stockRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || ledgerRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || issueRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || stocktakeRepository.existsByTenantIdAndMaterialId(tenantId, materialId)
                || returnRepository.existsByTenantIdAndMaterialId(tenantId, materialId);
    }

    public Supplier requireSupplier(Long id, LoginUser current) {
        Supplier supplier = supplierRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("供应商不存在"));
        scopeService.assertSiteAccess(current, supplier.getSiteId());
        return supplier;
    }

    /**
     * 悲观写锁读取材料档案：用于改名/改单位校验及 M4 引用创建路径（采购、过磅）串行化。
     */
    public MaterialArchive requireMaterialForUpdate(Long id, LoginUser current) {
        MaterialArchive material = materialRepository.findByIdAndTenantIdForUpdate(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("材料档案不存在"));
        scopeService.assertSiteAccess(current, material.getSiteId());
        return material;
    }

    private String validateMaterialType(String type) {
        String normalized = StringUtils.hasText(type) ? type.trim().toUpperCase() : "OTHER";
        if (!M3Constants.MATERIAL_TYPES.contains(normalized)) {
            throw BizException.badRequest("无效的材料类别：" + type);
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

    private SupplierVo toSupplierVo(Supplier s) {
        return new SupplierVo(s.getId(), s.getSiteId(), s.getCode(), s.getName(), s.getContactName(),
                s.getContactPhone(), s.getAddress(), s.getStatus(), s.getRemark(), s.getCreatedAt());
    }

    private MaterialVo toMaterialVo(MaterialArchive m) {
        return new MaterialVo(m.getId(), m.getSiteId(), m.getMaterialName(), m.getMaterialCode(), m.getUnit(),
                m.getMaterialType(), m.getSafetyStock(), m.getStatus(), m.getRemark(), m.getCreatedAt());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
