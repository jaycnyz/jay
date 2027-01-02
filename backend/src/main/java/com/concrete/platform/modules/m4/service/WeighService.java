package com.concrete.platform.modules.m4.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.service.M3Constants;
import com.concrete.platform.modules.m4.dto.WeighDtos.BatchVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionCreateRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionItemSaveRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionItemVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionResultRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionResultVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.WeighCreateRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.WeighVo;
import com.concrete.platform.modules.m4.entity.ArrivalAppointment;
import com.concrete.platform.modules.m4.entity.InspectionItem;
import com.concrete.platform.modules.m4.entity.InspectionRecord;
import com.concrete.platform.modules.m4.entity.InspectionResult;
import com.concrete.platform.modules.m4.entity.InventoryStock;
import com.concrete.platform.modules.m4.entity.MaterialArchive;
import com.concrete.platform.modules.m4.entity.MaterialBatch;
import com.concrete.platform.modules.m4.entity.PurchaseOrder;
import com.concrete.platform.modules.m4.entity.Supplier;
import com.concrete.platform.modules.m4.entity.WeighRecord;
import com.concrete.platform.modules.m4.repository.InspectionItemRepository;
import com.concrete.platform.modules.m4.repository.InspectionRecordRepository;
import com.concrete.platform.modules.m4.repository.InspectionResultRepository;
import com.concrete.platform.modules.m4.repository.InventoryStockRepository;
import com.concrete.platform.modules.m4.repository.MaterialArchiveRepository;
import com.concrete.platform.modules.m4.repository.MaterialBatchRepository;
import com.concrete.platform.modules.m4.repository.MaterialReturnRepository;
import com.concrete.platform.modules.m4.repository.PurchaseOrderRepository;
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
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WeighService {

    private final WeighRecordRepository weighRepository;
    private final MaterialBatchRepository batchRepository;
    private final InspectionRecordRepository inspectionRepository;
    private final InspectionResultRepository resultRepository;
    private final InspectionItemRepository itemRepository;
    private final MaterialArchiveRepository materialRepository;
    private final SupplierRepository supplierRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final InventoryStockRepository stockRepository;
    private final MaterialReturnRepository returnRepository;
    private final PurchaseService purchaseService;
    private final StockService stockService;
    private final M4ScopeService scopeService;

    public WeighService(WeighRecordRepository weighRepository,
                        MaterialBatchRepository batchRepository,
                        InspectionRecordRepository inspectionRepository,
                        InspectionResultRepository resultRepository,
                        InspectionItemRepository itemRepository,
                        MaterialArchiveRepository materialRepository,
                        SupplierRepository supplierRepository,
                        PurchaseOrderRepository purchaseOrderRepository,
                        InventoryStockRepository stockRepository,
                        MaterialReturnRepository returnRepository,
                        PurchaseService purchaseService,
                        StockService stockService,
                        M4ScopeService scopeService) {
        this.weighRepository = weighRepository;
        this.batchRepository = batchRepository;
        this.inspectionRepository = inspectionRepository;
        this.resultRepository = resultRepository;
        this.itemRepository = itemRepository;
        this.materialRepository = materialRepository;
        this.supplierRepository = supplierRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.stockRepository = stockRepository;
        this.returnRepository = returnRepository;
        this.purchaseService = purchaseService;
        this.stockService = stockService;
        this.scopeService = scopeService;
    }

    // ---------- 快检项目配置 ----------

    public List<InspectionItemVo> inspectionItems(String status) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return itemRepository.findAll().stream()
                .filter(i -> tenantId == i.getTenantId())
                .filter(i -> scopeService.canAccess(current, i.getSiteId()))
                .filter(i -> !StringUtils.hasText(status) || status.trim().equals(i.getStatus()))
                .sorted(Comparator.comparing(InspectionItem::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(InspectionItem::getId))
                .map(this::toItemVo)
                .toList();
    }

    @Transactional
    public InspectionItemVo createInspectionItem(InspectionItemSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        String name = request.itemName().trim();
        if (itemRepository.existsByTenantIdAndSiteIdAndItemName(tenantId, siteId, name)) {
            throw BizException.conflict("本站点已存在同名快检项目：" + name);
        }
        InspectionItem item = new InspectionItem();
        item.setTenantId(tenantId);
        item.setSiteId(siteId);
        applyItem(item, request, name);
        item.setCreatedBy(current.getId());
        itemRepository.save(item);
        return toItemVo(item);
    }

    @Transactional
    public InspectionItemVo updateInspectionItem(Long id, InspectionItemSaveRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        InspectionItem item = itemRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> BizException.notFound("快检项目不存在"));
        scopeService.assertSiteAccess(current, item.getSiteId());
        String name = request.itemName().trim();
        if (itemRepository.existsByTenantIdAndSiteIdAndItemNameAndIdNot(tenantId, item.getSiteId(), name, id)) {
            throw BizException.conflict("本站点已存在同名快检项目：" + name);
        }
        applyItem(item, request, name);
        itemRepository.save(item);
        return toItemVo(item);
    }

    private void applyItem(InspectionItem item, InspectionItemSaveRequest request, String name) {
        item.setItemName(name);
        item.setItemCode(trimToNull(request.itemCode()));
        String type = trimToNull(request.materialType());
        if (type != null && !M3Constants.MATERIAL_TYPES.contains(type.toUpperCase())) {
            throw BizException.badRequest("无效的材料类别：" + type);
        }
        item.setMaterialType(type == null ? null : type.toUpperCase());
        item.setUnit(trimToNull(request.unit()));
        item.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        item.setStatus(validateStatus(request.status()));
        item.setRemark(trimToNull(request.remark()));
        item.setUpdatedBy(scopeService.current().getId());
    }

    // ---------- 过磅 ----------

    public PageResult<WeighVo> weighPage(int page, int size, String keyword, String status, Long materialId,
                                          Long supplierId, Instant startTime, Instant endTime) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<WeighRecord> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("billNo")), pattern),
                        cb.like(cb.lower(root.get("vehicleNo")), pattern)));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("weighedAt"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("weighedAt"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<WeighRecord> result = weighRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "weighedAt", "id")));
        return PageResult.of(toWeighVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public WeighVo createWeigh(WeighCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        // 锁定材料行：与材料改名/改单位校验串行化，避免并发下过磅引用越过一致性校验
        MaterialArchive material = materialRepository.findByIdAndTenantIdForUpdate(request.materialId(), tenantId)
                .orElseThrow(() -> BizException.notFound("材料档案不存在"));
        scopeService.assertSiteAccess(current, material.getSiteId());
        Supplier supplier = supplierRepository.findByIdAndTenantId(request.supplierId(), tenantId)
                .orElseThrow(() -> BizException.notFound("供应商不存在"));
        scopeService.assertSiteAccess(current, supplier.getSiteId());
        if (!material.getSiteId().equals(supplier.getSiteId())) {
            throw BizException.badRequest("材料与供应商不属于同一站点");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(material.getStatus())) {
            throw BizException.badRequest("材料档案已停用");
        }
        if (!SystemConstants.STATUS_ENABLED.equals(supplier.getStatus())) {
            throw BizException.badRequest("供应商已停用");
        }
        // 全局加锁顺序：材料档案（已锁） -> 采购订单 -> 到货预约，避免与采购取消/编辑交叉持锁死锁
        PurchaseOrder order = null;
        ArrivalAppointment appointment = null;
        if (request.appointmentId() != null) {
            Long appointmentOrderId = purchaseService.findAppointmentOrderId(request.appointmentId(), current);
            if (request.purchaseOrderId() != null
                    && !request.purchaseOrderId().equals(appointmentOrderId)) {
                throw BizException.badRequest("到货预约与采购订单不匹配");
            }
            order = purchaseService.requirePurchaseOrder(appointmentOrderId, current);
            appointment = purchaseService.requireAppointment(request.appointmentId(), current);
            if (!appointment.getPurchaseOrderId().equals(order.getId())) {
                throw BizException.badRequest("到货预约与采购订单不匹配");
            }
            if (!"PLANNED".equals(appointment.getStatus())) {
                throw BizException.badRequest("到货预约状态不允许过磅");
            }
        } else if (request.purchaseOrderId() != null) {
            order = purchaseService.requirePurchaseOrder(request.purchaseOrderId(), current);
        }
        if (order != null) {
            if (!order.getMaterialId().equals(material.getId()) || !order.getSupplierId().equals(supplier.getId())) {
                throw BizException.badRequest("采购订单与材料/供应商不匹配");
            }
            if (!"CONFIRMED".equals(order.getStatus()) && !"ARRIVED".equals(order.getStatus())) {
                throw BizException.badRequest("采购订单状态不允许过磅");
            }
        }
        BigDecimal gross = request.grossWeight();
        BigDecimal tare = request.tareWeight();
        BigDecimal net = request.netWeight();
        if (gross.compareTo(tare) <= 0) {
            throw BizException.badRequest("毛重必须大于皮重");
        }
        BigDecimal computed = gross.subtract(tare);
        if (net.compareTo(computed) != 0) {
            throw BizException.badRequest("净重必须等于毛重减皮重");
        }
        if (net.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("净重必须大于 0");
        }
        WeighRecord record = new WeighRecord();
        record.setTenantId(tenantId);
        record.setSiteId(material.getSiteId());
        record.setBillNo(generateBillNo(tenantId));
        record.setVehicleNo(request.vehicleNo().trim());
        record.setMaterialId(material.getId());
        record.setSupplierId(supplier.getId());
        record.setPurchaseOrderId(order == null ? null : order.getId());
        record.setAppointmentId(appointment == null ? null : appointment.getId());
        record.setGrossWeight(gross);
        record.setTareWeight(tare);
        record.setNetWeight(net);
        record.setWeighedAt(request.weighedAt());
        record.setPhotoUrl(validatePhotoUrl(request.photoUrl()));
        record.setSource("MANUAL");
        record.setStatus("WEIGHED");
        record.setRemark(trimToNull(request.remark()));
        record.setCreatedBy(current.getId());
        record.setUpdatedBy(current.getId());
        weighRepository.save(record);
        purchaseService.markArrivedOnWeigh(appointment, order, current);
        return toWeighVoList(List.of(record)).get(0);
    }

    // ---------- 进厂检验与批次 ----------

    @Transactional
    public InspectionVo createInspection(InspectionCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        // 锁定过磅单：并发检验串行化，避免重复创建批次触发唯一约束冲突
        WeighRecord weigh = weighRepository.findByIdAndTenantIdForUpdate(request.weighRecordId(), tenantId)
                .orElseThrow(() -> BizException.notFound("过磅单不存在"));
        scopeService.assertSiteAccess(current, weigh.getSiteId());
        if (!"WEIGHED".equals(weigh.getStatus()) || batchRepository.existsByWeighRecordId(weigh.getId())) {
            throw BizException.badRequest("该磅单已检验/已入库/已退货，不能重复检验");
        }
        // 全局锁顺序：过磅单 -> 材料档案 -> 采购订单；批次插入的外键检查会隐式锁定材料/订单，先显式加锁避免死锁
        MaterialArchive material = materialRepository.findByIdAndTenantIdForUpdate(weigh.getMaterialId(), tenantId)
                .orElseThrow(() -> BizException.notFound("材料档案不存在"));
        scopeService.assertSiteAccess(current, material.getSiteId());
        if (weigh.getPurchaseOrderId() != null) {
            purchaseService.requirePurchaseOrder(weigh.getPurchaseOrderId(), current);
        }
        String conclusion = request.conclusion() == null ? "" : request.conclusion().trim().toUpperCase();
        if (!"PASS".equals(conclusion) && !"FAIL".equals(conclusion)) {
            throw BizException.badRequest("检验结论仅支持 PASS / FAIL");
        }
        BigDecimal moisture = request.moistureContent() == null ? BigDecimal.ZERO : request.moistureContent();
        if (moisture.compareTo(BigDecimal.ZERO) < 0 || moisture.compareTo(new BigDecimal("100")) > 0) {
            throw BizException.badRequest("含水率需在 0-100 之间");
        }
        List<InspectionResult> results = new ArrayList<>();
        boolean anyUnqualified = false;
        int index = 0;
        for (InspectionResultRequest itemReq : request.items()) {
            InspectionItem item = itemRepository.findByIdAndTenantId(itemReq.itemId(), tenantId)
                    .orElseThrow(() -> BizException.notFound("快检项目不存在"));
            if (!item.getSiteId().equals(weigh.getSiteId())) {
                throw BizException.badRequest("快检项目不属于本站点");
            }
            if (!SystemConstants.STATUS_ENABLED.equals(item.getStatus())) {
                throw BizException.badRequest("快检项目已停用：" + item.getItemName());
            }
            if (StringUtils.hasText(item.getMaterialType())
                    && !item.getMaterialType().equalsIgnoreCase(material.getMaterialType())) {
                throw BizException.badRequest("快检项目[" + item.getItemName() + "]不适用于该材料类别");
            }
            if (!Boolean.TRUE.equals(itemReq.qualified())) {
                anyUnqualified = true;
            }
            InspectionResult result = new InspectionResult();
            result.setTenantId(tenantId);
            result.setItemId(item.getId());
            result.setItemName(item.getItemName());
            result.setItemCode(item.getItemCode());
            result.setUnit(item.getUnit());
            result.setResultValue(itemReq.resultValue().trim());
            result.setQualified(itemReq.qualified());
            result.setSortOrder(item.getSortOrder() == null ? index : item.getSortOrder());
            result.setCreatedBy(current.getId());
            result.setUpdatedBy(current.getId());
            results.add(result);
            index++;
        }
        if ("PASS".equals(conclusion) && anyUnqualified) {
            throw BizException.badRequest("存在不合格快检项，检验结论不能为通过");
        }
        Instant inspectedAt = request.inspectedAt() == null ? Instant.now() : request.inspectedAt();

        MaterialBatch batch = new MaterialBatch();
        batch.setTenantId(tenantId);
        batch.setSiteId(weigh.getSiteId());
        batch.setBatchNo(generateBatchNo(tenantId));
        batch.setMaterialId(weigh.getMaterialId());
        batch.setSupplierId(weigh.getSupplierId());
        batch.setWeighRecordId(weigh.getId());
        batch.setPurchaseOrderId(weigh.getPurchaseOrderId());
        batch.setNetWeight(weigh.getNetWeight());
        batch.setMoistureContent(moisture);
        batch.setInspectionConclusion(conclusion);
        batch.setStatus("PASS".equals(conclusion) ? "PENDING_INBOUND" : "REJECTED");
        batch.setRemark(trimToNull(request.remark()));
        batch.setCreatedBy(current.getId());
        batch.setUpdatedBy(current.getId());
        batchRepository.save(batch);

        InspectionRecord inspection = new InspectionRecord();
        inspection.setTenantId(tenantId);
        inspection.setSiteId(weigh.getSiteId());
        inspection.setBatchId(batch.getId());
        inspection.setBatchNo(batch.getBatchNo());
        inspection.setWeighRecordId(weigh.getId());
        inspection.setMaterialId(weigh.getMaterialId());
        inspection.setSupplierId(weigh.getSupplierId());
        inspection.setInspectedAt(inspectedAt);
        inspection.setConclusion(conclusion);
        inspection.setMoistureContent(moisture);
        inspection.setRemark(trimToNull(request.remark()));
        inspection.setCreatedBy(current.getId());
        inspection.setUpdatedBy(current.getId());
        inspectionRepository.save(inspection);
        batch.setInspectionId(inspection.getId());
        batchRepository.save(batch);
        results.forEach(r -> {
            r.setInspectionId(inspection.getId());
            resultRepository.save(r);
        });
        return toInspectionVo(inspection, results);
    }

    public PageResult<BatchVo> batchPage(int page, int size, String keyword, Long materialId, Long supplierId,
                                          String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MaterialBatch> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (!current.isAllScope()) {
                predicates.add(current.getSiteId() == null ? cb.disjunction()
                        : cb.equal(root.get("siteId"), current.getSiteId()));
            }
            if (StringUtils.hasText(keyword)) {
                predicates.add(cb.like(cb.lower(root.get("batchNo")), "%" + keyword.trim().toLowerCase() + "%"));
            }
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MaterialBatch> result = batchRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(toBatchVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public BatchVo inbound(Long batchId) {
        LoginUser current = scopeService.current();
        // 悲观写锁锁定批次行，防止并发重复入库
        MaterialBatch batch = stockService.requireBatchForUpdate(batchId, current);
        if ("IN_STOCK".equals(batch.getStatus())) {
            throw BizException.badRequest("批次已入库");
        }
        if ("REJECTED".equals(batch.getStatus()) || "FAIL".equals(batch.getInspectionConclusion())) {
            throw BizException.badRequest("检验不合格，禁止入库");
        }
        if ("RETURNED".equals(batch.getStatus())) {
            throw BizException.badRequest("批次已退货，不可入库");
        }
        if (!"PENDING_INBOUND".equals(batch.getStatus()) || !"PASS".equals(batch.getInspectionConclusion())) {
            throw BizException.badRequest("批次未通过检验，禁止入库");
        }
        batch.setStatus("IN_STOCK");
        batch.setInboundTime(Instant.now());
        batch.setUpdatedBy(current.getId());
        batchRepository.save(batch);
        stockService.receiveInbound(batch, current);
        // 隐式更新顺序（NO KEY UPDATE）：入库已持有 MaterialBatch -> InventoryStock 锁，
        // 随后更新过磅单与采购订单状态；全局登记顺序为 Batch -> Stock ->（隐式）WeighRecord -> PurchaseOrder。
        WeighRecord weigh = weighRepository.findByIdAndTenantId(batch.getWeighRecordId(), batch.getTenantId())
                .orElse(null);
        if (weigh != null) {
            weigh.setStatus("INBOUND");
            weigh.setUpdatedBy(current.getId());
            weighRepository.save(weigh);
        }
        if (batch.getPurchaseOrderId() != null) {
            PurchaseOrder order = purchaseOrderRepository.findByIdAndTenantId(
                    batch.getPurchaseOrderId(), batch.getTenantId()).orElse(null);
            purchaseService.markCompletedOnInbound(order, current);
        }
        return toBatchVoList(List.of(batch)).get(0);
    }

    private List<WeighVo> toWeighVoList(List<WeighRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        records.stream().map(WeighRecord::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                        records.stream().map(WeighRecord::getSupplierId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        Map<Long, PurchaseOrder> orderMap = purchaseOrderRepository.findAllById(
                        records.stream().map(WeighRecord::getPurchaseOrderId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(PurchaseOrder::getId, Function.identity()));
        return records.stream().map(w -> {
            MaterialArchive material = materialMap.get(w.getMaterialId());
            Supplier supplier = supplierMap.get(w.getSupplierId());
            PurchaseOrder order = w.getPurchaseOrderId() == null ? null : orderMap.get(w.getPurchaseOrderId());
            return new WeighVo(w.getId(), w.getSiteId(), w.getBillNo(), w.getVehicleNo(), w.getMaterialId(),
                    material == null ? null : material.getMaterialName(), material == null ? null : material.getUnit(),
                    w.getSupplierId(), supplier == null ? null : supplier.getName(), w.getPurchaseOrderId(),
                    order == null ? null : order.getOrderNo(), w.getAppointmentId(), w.getGrossWeight(),
                    w.getTareWeight(), w.getNetWeight(), w.getWeighedAt(), sanitizePhotoUrl(w.getPhotoUrl()),
                    w.getSource(), w.getStatus(), w.getRemark(), w.getCreatedAt());
        }).toList();
    }

    private List<BatchVo> toBatchVoList(List<MaterialBatch> batches) {
        if (batches.isEmpty()) {
            return List.of();
        }
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        batches.stream().map(MaterialBatch::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                        batches.stream().map(MaterialBatch::getSupplierId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        // 批量查询库存与退货合计，避免逐批次 N+1 查询（均按租户过滤）
        long tenantId = batches.get(0).getTenantId();
        List<Long> batchIds = batches.stream().map(MaterialBatch::getId).toList();
        Map<Long, BigDecimal> stockMap = stockRepository.findByTenantIdAndBatchIdIn(tenantId, batchIds).stream()
                .collect(Collectors.toMap(InventoryStock::getBatchId, s -> zeroIfNull(s.getQuantity())));
        Map<Long, BigDecimal> returnedMap = returnRepository
                .sumQuantityByBatchIds(tenantId, batchIds).stream()
                .collect(Collectors.toMap(MaterialReturnRepository.BatchReturnSum::getBatchId,
                        s -> zeroIfNull(s.getQuantity())));
        return batches.stream().map(b -> {
            MaterialArchive material = materialMap.get(b.getMaterialId());
            Supplier supplier = supplierMap.get(b.getSupplierId());
            return new BatchVo(b.getId(), b.getSiteId(), b.getBatchNo(), b.getMaterialId(),
                    material == null ? null : material.getMaterialName(), material == null ? null : material.getUnit(),
                    b.getSupplierId(), supplier == null ? null : supplier.getName(), b.getWeighRecordId(),
                    b.getPurchaseOrderId(), b.getNetWeight(), b.getMoistureContent(), b.getInspectionConclusion(),
                    b.getInspectionId(), b.getStatus(), b.getInboundTime(), b.getRemark(), b.getCreatedAt(),
                    stockMap.getOrDefault(b.getId(), BigDecimal.ZERO),
                    returnedMap.getOrDefault(b.getId(), BigDecimal.ZERO));
        }).toList();
    }

    private InspectionVo toInspectionVo(InspectionRecord inspection, List<InspectionResult> results) {
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                List.of(inspection.getMaterialId())).stream()
                .collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                List.of(inspection.getSupplierId())).stream()
                .collect(Collectors.toMap(Supplier::getId, Function.identity()));
        MaterialArchive material = materialMap.get(inspection.getMaterialId());
        Supplier supplier = supplierMap.get(inspection.getSupplierId());
        List<InspectionResultVo> itemVos = results.stream()
                .sorted(Comparator.comparing(r -> r.getSortOrder() == null ? 0 : r.getSortOrder()))
                .map(r -> new InspectionResultVo(r.getId(), r.getItemId(), r.getItemName(), r.getItemCode(),
                        r.getUnit(), r.getResultValue(), r.getQualified(), r.getSortOrder()))
                .toList();
        return new InspectionVo(inspection.getId(), inspection.getSiteId(), inspection.getBatchId(),
                inspection.getBatchNo(), inspection.getWeighRecordId(), inspection.getMaterialId(),
                material == null ? null : material.getMaterialName(), inspection.getSupplierId(),
                supplier == null ? null : supplier.getName(), inspection.getInspectedAt(),
                inspection.getConclusion(), inspection.getMoistureContent(), inspection.getRemark(),
                inspection.getCreatedAt(), itemVos);
    }

    private InspectionItemVo toItemVo(InspectionItem i) {
        return new InspectionItemVo(i.getId(), i.getSiteId(), i.getItemName(), i.getItemCode(), i.getMaterialType(),
                i.getUnit(), i.getSortOrder(), i.getStatus(), i.getRemark());
    }

    private String generateBillNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "WB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!weighRepository.existsByTenantIdAndBillNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成磅单号失败，请重试");
    }

    private String generateBatchNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "BAT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!batchRepository.existsByTenantIdAndBatchNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成批次号失败，请重试");
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    /**
     * 磅单照片地址仅允许 http/https 协议（可空），防止 javascript:/data:/file: 等危险协议入库。
     */
    private String validatePhotoUrl(String photoUrl) {
        String trimmed = trimToNull(photoUrl);
        if (trimmed == null) {
            return null;
        }
        if (trimmed.length() > 500) {
            throw BizException.badRequest("磅单照片地址长度不能超过 500 位");
        }
        if (!isSafePhotoUrl(trimmed)) {
            throw BizException.badRequest("磅单照片地址仅支持 http/https 协议");
        }
        return trimmed;
    }

    /**
     * 输出存量数据兜底：历史记录中若存在非 http/https 或格式非法的照片地址，按无照片处理，避免前端直链风险。
     */
    private String sanitizePhotoUrl(String photoUrl) {
        String trimmed = trimToNull(photoUrl);
        if (trimmed == null) {
            return null;
        }
        return isSafePhotoUrl(trimmed) ? trimmed : null;
    }

    private boolean isSafePhotoUrl(String value) {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            return scheme != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
