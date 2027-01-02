package com.concrete.platform.modules.m4.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m1.entity.BizOrder;
import com.concrete.platform.modules.m1.repository.BizOrderRepository;
import com.concrete.platform.modules.m2.entity.ProductionTask;
import com.concrete.platform.modules.m2.repository.ProductionTaskRepository;
import com.concrete.platform.modules.m3.entity.MixRecipe;
import com.concrete.platform.modules.m3.entity.MixRecipeItem;
import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import com.concrete.platform.modules.m3.service.M3Constants;
import com.concrete.platform.modules.m3.repository.MixRecipeItemRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeVersionRepository;
import com.concrete.platform.modules.m4.dto.InventoryDtos.ActualOverride;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushResultVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushTaskOption;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BatchStockVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.IssueCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.IssueVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.LedgerVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.LossCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.ReturnCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.ReturnVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StockSummaryVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StocktakeCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StocktakeVo;
import com.concrete.platform.modules.m4.entity.InventoryStock;
import com.concrete.platform.modules.m4.entity.MaterialArchive;
import com.concrete.platform.modules.m4.entity.MaterialBatch;
import com.concrete.platform.modules.m4.entity.MaterialIssue;
import com.concrete.platform.modules.m4.entity.MaterialReturn;
import com.concrete.platform.modules.m4.entity.StockLedger;
import com.concrete.platform.modules.m4.entity.Stocktake;
import com.concrete.platform.modules.m4.entity.Supplier;
import com.concrete.platform.modules.m4.entity.WeighRecord;
import com.concrete.platform.modules.m4.repository.InventoryStockRepository;
import com.concrete.platform.modules.m4.repository.MaterialArchiveRepository;
import com.concrete.platform.modules.m4.repository.MaterialBatchRepository;
import com.concrete.platform.modules.m4.repository.MaterialIssueRepository;
import com.concrete.platform.modules.m4.repository.MaterialReturnRepository;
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
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class StockService {

    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    private final InventoryStockRepository stockRepository;
    private final StockLedgerRepository ledgerRepository;
    private final MaterialArchiveRepository materialRepository;
    private final SupplierRepository supplierRepository;
    private final MaterialBatchRepository batchRepository;
    private final WeighRecordRepository weighRecordRepository;
    private final MaterialIssueRepository issueRepository;
    private final StocktakeRepository stocktakeRepository;
    private final MaterialReturnRepository returnRepository;
    private final ProductionTaskRepository taskRepository;
    private final BizOrderRepository orderRepository;
    private final MixRecipeVersionRepository recipeVersionRepository;
    private final MixRecipeRepository recipeRepository;
    private final MixRecipeItemRepository recipeItemRepository;
    private final M4ScopeService scopeService;

    public StockService(InventoryStockRepository stockRepository,
                        StockLedgerRepository ledgerRepository,
                        MaterialArchiveRepository materialRepository,
                        SupplierRepository supplierRepository,
                        MaterialBatchRepository batchRepository,
                        WeighRecordRepository weighRecordRepository,
                        MaterialIssueRepository issueRepository,
                        StocktakeRepository stocktakeRepository,
                        MaterialReturnRepository returnRepository,
                        ProductionTaskRepository taskRepository,
                        BizOrderRepository orderRepository,
                        MixRecipeVersionRepository recipeVersionRepository,
                        MixRecipeRepository recipeRepository,
                        MixRecipeItemRepository recipeItemRepository,
                        M4ScopeService scopeService) {
        this.stockRepository = stockRepository;
        this.ledgerRepository = ledgerRepository;
        this.materialRepository = materialRepository;
        this.supplierRepository = supplierRepository;
        this.batchRepository = batchRepository;
        this.weighRecordRepository = weighRecordRepository;
        this.issueRepository = issueRepository;
        this.stocktakeRepository = stocktakeRepository;
        this.returnRepository = returnRepository;
        this.taskRepository = taskRepository;
        this.orderRepository = orderRepository;
        this.recipeVersionRepository = recipeVersionRepository;
        this.recipeRepository = recipeRepository;
        this.recipeItemRepository = recipeItemRepository;
        this.scopeService = scopeService;
    }

    /**
     * 检验合格批次入库：增加批次库存并写入 INBOUND 流水。
     */
    @Transactional
    public void receiveInbound(MaterialBatch batch, LoginUser current) {
        // 入库时锁定批次库存行（不存在则依赖唯一约束 + 批次行锁保证不重复创建）
        InventoryStock stock = stockRepository
                .findForUpdate(batch.getTenantId(), batch.getSiteId(), batch.getMaterialId(), batch.getId())
                .orElseGet(() -> {
                    InventoryStock created = new InventoryStock();
                    created.setTenantId(batch.getTenantId());
                    created.setSiteId(batch.getSiteId());
                    created.setMaterialId(batch.getMaterialId());
                    created.setBatchId(batch.getId());
                    created.setBatchNo(batch.getBatchNo());
                    created.setCreatedBy(current.getId());
                    return created;
                });
        stock.setQuantity(safe(stock.getQuantity()).add(batch.getNetWeight()));
        stock.setUpdatedBy(current.getId());
        stockRepository.save(stock);
        saveLedger(batch.getSiteId(), batch.getMaterialId(), batch.getId(), batch.getBatchNo(), "INBOUND", "IN",
                batch.getNetWeight(), "BATCH", batch.getId(), batch.getBatchNo(), Instant.now(),
                "检验合格入库", current);
    }

    public List<StockSummaryVo> stockSummary(String keyword, Long siteIdFilter) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        List<MaterialArchive> materials = materialRepository.findAll().stream()
                .filter(m -> tenantId == m.getTenantId())
                .filter(m -> scopeService.canAccess(current, m.getSiteId()))
                .filter(m -> siteIdFilter == null || siteIdFilter.equals(m.getSiteId()))
                .filter(m -> !StringUtils.hasText(keyword)
                        || m.getMaterialName().toLowerCase().contains(keyword.trim().toLowerCase())
                        || (m.getMaterialCode() != null && m.getMaterialCode().toLowerCase().contains(keyword.trim().toLowerCase())))
                .sorted(Comparator.comparing(MaterialArchive::getId))
                .toList();
        List<StockSummaryVo> result = new ArrayList<>();
        for (MaterialArchive material : materials) {
            List<InventoryStock> rows = stockRepository
                    .findByTenantIdAndSiteIdAndMaterialIdOrderByBatchIdAsc(tenantId, material.getSiteId(), material.getId());
            BigDecimal total = rows.stream().map(s -> safe(s.getQuantity())).reduce(BigDecimal.ZERO, BigDecimal::add);
            int batchCount = (int) rows.stream().filter(s -> safe(s.getQuantity()).compareTo(BigDecimal.ZERO) > 0).count();
            BigDecimal safety = safe(material.getSafetyStock());
            result.add(new StockSummaryVo(material.getId(), material.getMaterialName(), material.getMaterialCode(),
                    material.getMaterialType(), material.getUnit(), total, safety, total.compareTo(safety) < 0, batchCount));
        }
        return result;
    }

    public List<BatchStockVo> batchStock(Long materialId) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        MaterialArchive material = requireMaterial(materialId, current);
        List<InventoryStock> rows = stockRepository
                .findByTenantIdAndSiteIdAndMaterialIdOrderByBatchIdAsc(tenantId, material.getSiteId(), material.getId())
                .stream().filter(s -> safe(s.getQuantity()).compareTo(BigDecimal.ZERO) > 0).toList();
        Map<Long, MaterialBatch> batchMap = batchRepository.findAllById(
                        rows.stream().map(InventoryStock::getBatchId).toList())
                .stream().collect(Collectors.toMap(MaterialBatch::getId, Function.identity()));
        return rows.stream().map(s -> {
            MaterialBatch batch = batchMap.get(s.getBatchId());
            return new BatchStockVo(s.getBatchId(), s.getBatchNo(), material.getId(), material.getMaterialName(),
                    material.getUnit(), s.getQuantity(), batch == null ? null : batch.getInboundTime());
        }).toList();
    }

    public PageResult<LedgerVo> ledgerPage(int page, int size, Long materialId, Long batchId, String bizType,
                                           Instant startTime, Instant endTime) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<StockLedger> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applySiteScope(current, root, cb, predicates);
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (batchId != null) {
                predicates.add(cb.equal(root.get("batchId"), batchId));
            }
            if (StringUtils.hasText(bizType)) {
                predicates.add(cb.equal(root.get("bizType"), bizType.trim()));
            }
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<StockLedger> result = ledgerRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "occurredAt", "id")));
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        result.getContent().stream().map(StockLedger::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        List<LedgerVo> list = result.getContent().stream().map(l -> {
            MaterialArchive material = materialMap.get(l.getMaterialId());
            return new LedgerVo(l.getId(), l.getSiteId(), l.getMaterialId(),
                    material == null ? null : material.getMaterialName(), material == null ? null : material.getUnit(),
                    l.getBatchId(), l.getBatchNo(), l.getBizType(), l.getDirection(), l.getQuantity(),
                    l.getReferenceType(), l.getReferenceId(), l.getReferenceNo(), l.getOccurredAt(),
                    l.getRemark(), l.getCreatedAt());
        }).toList();
        return PageResult.of(list, result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public PageResult<IssueVo> issuePage(int page, int size, String issueType, Long materialId, Long taskId) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MaterialIssue> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applySiteScope(current, root, cb, predicates);
            if (StringUtils.hasText(issueType)) {
                predicates.add(cb.equal(root.get("issueType"), issueType.trim().toUpperCase()));
            }
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (taskId != null) {
                predicates.add(cb.equal(root.get("taskId"), taskId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MaterialIssue> result = issueRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(toIssueVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public IssueVo manualIssue(IssueCreateRequest request) {
        LoginUser current = scopeService.current();
        MaterialArchive material = requireMaterial(request.materialId(), current);
        BigDecimal quantity = normalizeQuantity(request.quantity());
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("领用数量必须大于 0");
        }
        if (request.batchId() != null) {
            MaterialBatch batch = requireBatch(request.batchId(), current);
            if (!Objects.equals(batch.getMaterialId(), material.getId())) {
                throw BizException.badRequest("批次与材料不匹配");
            }
        }
        Instant occurredAt = request.occurredAt() == null ? Instant.now() : request.occurredAt();
        MaterialIssue issue = new MaterialIssue();
        issue.setTenantId(scopeService.tenantId());
        issue.setSiteId(material.getSiteId());
        issue.setIssueNo(generateIssueNo());
        issue.setIssueType("MANUAL");
        issue.setMaterialId(material.getId());
        issue.setBatchId(request.batchId());
        issue.setQuantity(quantity);
        issue.setOccurredAt(occurredAt);
        issue.setRemark(trimToNull(request.remark()));
        issue.setCreatedBy(current.getId());
        issue.setUpdatedBy(current.getId());
        issueRepository.save(issue);
        consume(material.getSiteId(), material.getId(), request.batchId(), quantity, "ISSUE", "ISSUE",
                issue.getId(), issue.getIssueNo(), occurredAt, trimToNull(request.remark()), current);
        return toIssueVoList(List.of(issue)).get(0);
    }

    @Transactional
    public BackflushResultVo backflush(BackflushRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        // 锁定任务行：同一任务的并发倒冲串行执行，避免重复扣减库存
        ProductionTask task = taskRepository.findByIdAndTenantIdForUpdate(request.taskId(), tenantId)
                .orElseThrow(() -> BizException.notFound("任务单不存在"));
        scopeService.assertSiteAccess(current, task.getSiteId());
        if ("CANCELLED".equals(task.getStatus())) {
            throw BizException.badRequest("已取消任务单不可倒冲");
        }
        if (task.getRecipeVersionId() == null) {
            throw BizException.badRequest("任务单未绑定配方版本，不执行倒冲");
        }
        if (issueRepository.existsByTenantIdAndTaskIdAndIssueType(tenantId, task.getId(), "BACKFLUSH")) {
            throw BizException.badRequest("该任务单已执行过倒冲");
        }
        MixRecipeVersion version = recipeVersionRepository.findByIdAndTenantId(task.getRecipeVersionId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
        // 任务绑定版本口径：绑定时有效即可（含当前生效、或曾生效后失效）；草稿、待审、从未生效的版本拒绝倒冲
        if (!M3Constants.isVersionUsableForBoundTask(version.getStatus(), version.getEffectiveAt())) {
            throw BizException.badRequest("任务绑定的配方版本无效或从未生效，不执行倒冲");
        }
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(version.getRecipeId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        if (!recipe.getSiteId().equals(task.getSiteId())) {
            throw BizException.badRequest("配方版本与任务单不属于同一站点");
        }
        List<MixRecipeItem> items = recipeItemRepository.findByVersionIdOrderBySortOrderAscIdAsc(version.getId());
        if (items.isEmpty()) {
            throw BizException.badRequest("配方版本明细为空，无法倒冲");
        }
        Map<String, BigDecimal> overrides = new HashMap<>();
        if (request.overrides() != null) {
            for (ActualOverride override : request.overrides()) {
                overrides.put(override.materialName().trim(), override.actualQuantity());
            }
        }
        List<BackflushLine> lines = new ArrayList<>();
        for (MixRecipeItem item : items) {
            MaterialArchive material = materialRepository
                    .findByTenantIdAndSiteIdAndMaterialName(tenantId, task.getSiteId(), item.getMaterialName())
                    .orElseThrow(() -> BizException.badRequest("材料档案未维护，无法倒冲：" + item.getMaterialName()));
            if (!SystemConstants.STATUS_ENABLED.equals(material.getStatus())) {
                throw BizException.badRequest("材料档案已停用，无法倒冲：" + material.getMaterialName());
            }
            BigDecimal kg = item.getTheoreticalDosage().multiply(task.getVolume());
            BigDecimal theoretical = normalizeQuantity(kgToArchiveUnit(kg, material.getUnit()));
            BigDecimal actual = normalizeQuantity(overrides.containsKey(item.getMaterialName())
                    ? overrides.get(item.getMaterialName()) : theoretical);
            if (actual == null || actual.compareTo(BigDecimal.ZERO) < 0) {
                throw BizException.badRequest("材料[" + item.getMaterialName() + "]实际用量不能为负数");
            }
            lines.add(new BackflushLine(material, theoretical, actual));
        }
        for (String overrideName : overrides.keySet()) {
            if (items.stream().noneMatch(i -> i.getMaterialName().equals(overrideName))) {
                throw BizException.badRequest("配方中不存在材料：" + overrideName);
            }
        }
        // 按材料 ID 升序统一加锁：先锁各材料全部批次（Batch -> Stock），再逐材料扣减库存；
        // 库存流水插入时外键会隐式锁批次/材料，先持批次锁避免与退货/盘点/入库反向持锁死锁
        lines.stream().map(line -> line.material().getId()).distinct().sorted()
                .forEach(materialId -> batchRepository
                        .findByTenantIdAndSiteIdAndMaterialIdOrderByIdAscForUpdate(
                                tenantId, task.getSiteId(), materialId));
        Instant occurredAt = Instant.now();
        List<MaterialIssue> created = new ArrayList<>();
        for (BackflushLine line : lines) {
            MaterialIssue issue = new MaterialIssue();
            issue.setTenantId(tenantId);
            issue.setSiteId(task.getSiteId());
            issue.setIssueNo(generateIssueNo());
            issue.setIssueType("BACKFLUSH");
            issue.setTaskId(task.getId());
            issue.setRecipeVersionId(version.getId());
            issue.setMaterialId(line.material().getId());
            issue.setQuantity(line.actual());
            issue.setTheoreticalQuantity(line.theoretical());
            issue.setDiffQuantity(line.actual().subtract(line.theoretical()));
            issue.setOccurredAt(occurredAt);
            issue.setRemark(trimToNull(request.remark()));
            issue.setCreatedBy(current.getId());
            issue.setUpdatedBy(current.getId());
            issueRepository.save(issue);
            if (line.actual().compareTo(BigDecimal.ZERO) > 0) {
                consume(task.getSiteId(), line.material().getId(), null, line.actual(), "BACKFLUSH", "ISSUE",
                        issue.getId(), issue.getIssueNo(), occurredAt, trimToNull(request.remark()), current);
            }
            created.add(issue);
        }
        return new BackflushResultVo(task.getId(), task.getTaskNo(), version.getId(), version.getVersionNo(),
                recipe.getName(), task.getVolume(), toIssueVoList(created));
    }

    public List<BackflushTaskOption> backflushTasks() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        List<ProductionTask> tasks = taskRepository.findAll().stream()
                .filter(t -> tenantId == t.getTenantId())
                .filter(t -> scopeService.canAccess(current, t.getSiteId()))
                .filter(t -> !"CANCELLED".equals(t.getStatus()))
                .sorted(Comparator.comparing(ProductionTask::getId).reversed())
                .limit(100)
                .toList();
        Map<Long, MixRecipeVersion> versionMap = recipeVersionRepository.findAllById(
                        tasks.stream().map(ProductionTask::getRecipeVersionId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MixRecipeVersion::getId, Function.identity()));
        Map<Long, BizOrder> orderMap = orderRepository.findAllById(
                        tasks.stream().map(ProductionTask::getOrderId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(BizOrder::getId, Function.identity()));
        return tasks.stream().map(t -> {
            MixRecipeVersion v = t.getRecipeVersionId() == null ? null : versionMap.get(t.getRecipeVersionId());
            BizOrder order = orderMap.get(t.getOrderId());
            return new BackflushTaskOption(t.getId(), t.getTaskNo(), order == null ? null : order.getOrderNo(),
                    t.getStrengthGrade(), t.getVolume(), t.getStatus(), t.getRecipeVersionId(),
                    v == null ? null : v.getVersionNo(), v == null ? null : v.getStatus(),
                    t.getRecipeVersionId() != null);
        }).toList();
    }

    @Transactional
    public void recordLoss(LossCreateRequest request) {
        LoginUser current = scopeService.current();
        MaterialBatch batch = requireBatchForUpdate(request.batchId(), current);
        if (!"IN_STOCK".equals(batch.getStatus())) {
            throw BizException.badRequest("仅已入库批次可登记损耗");
        }
        BigDecimal quantity = normalizeQuantity(request.quantity());
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("损耗数量必须大于 0");
        }
        Instant occurredAt = request.occurredAt() == null ? Instant.now() : request.occurredAt();
        consume(batch.getSiteId(), batch.getMaterialId(), batch.getId(), quantity, "LOSS", "LOSS",
                null, generateNo("LOSS-", ledgerRepository::existsByTenantIdAndReferenceNo), occurredAt,
                trimToNull(request.reason()), current);
    }

    @Transactional
    public StocktakeVo stocktake(StocktakeCreateRequest request) {
        LoginUser current = scopeService.current();
        MaterialBatch batch = requireBatchForUpdate(request.batchId(), current);
        if (!"IN_STOCK".equals(batch.getStatus())) {
            throw BizException.badRequest("仅已入库批次可盘点");
        }
        // 锁定库存行后再读取账面数，避免与出库/其他盘点并发导致覆盖或账实不一致
        InventoryStock stock = stockRepository
                .findByBatchIdForUpdate(batch.getTenantId(), batch.getSiteId(), batch.getId())
                .orElseThrow(() -> BizException.badRequest("批次库存记录不存在"));
        BigDecimal book = normalizeQuantity(safe(stock.getQuantity()));
        BigDecimal counted = normalizeQuantity(request.countedQuantity());
        if (counted == null || counted.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest("实盘数量不能为负数");
        }
        BigDecimal diff = counted.subtract(book);
        String result = diff.compareTo(BigDecimal.ZERO) == 0 ? "MATCH"
                : (diff.compareTo(BigDecimal.ZERO) < 0 ? "LOSS" : "GAIN");
        Stocktake stocktake = new Stocktake();
        stocktake.setTenantId(scopeService.tenantId());
        stocktake.setSiteId(batch.getSiteId());
        stocktake.setStocktakeNo(generateNo("ST-", stocktakeRepository::existsByTenantIdAndStocktakeNo));
        stocktake.setBatchId(batch.getId());
        stocktake.setMaterialId(batch.getMaterialId());
        stocktake.setBatchNo(batch.getBatchNo());
        stocktake.setBookQuantity(book);
        stocktake.setCountedQuantity(counted);
        stocktake.setDiffQuantity(diff);
        stocktake.setResult(result);
        stocktake.setStocktakeDate(request.stocktakeDate());
        stocktake.setRemark(trimToNull(request.remark()));
        stocktake.setCreatedBy(current.getId());
        stocktake.setUpdatedBy(current.getId());
        stocktakeRepository.save(stocktake);
        if (diff.compareTo(BigDecimal.ZERO) != 0) {
            stock.setQuantity(counted);
            stock.setUpdatedBy(current.getId());
            stockRepository.save(stock);
            boolean loss = diff.compareTo(BigDecimal.ZERO) < 0;
            saveLedger(batch.getSiteId(), batch.getMaterialId(), batch.getId(), batch.getBatchNo(),
                    loss ? "STOCKTAKE_LOSS" : "STOCKTAKE_GAIN", loss ? "OUT" : "IN", diff.abs(),
                    "STOCKTAKE", stocktake.getId(), stocktake.getStocktakeNo(), Instant.now(),
                    trimToNull(request.remark()), current);
        }
        return toStocktakeVo(stocktake, materialMap(List.of(stocktake)));
    }

    public PageResult<StocktakeVo> stocktakePage(int page, int size, Long materialId, Long batchId,
                                                 LocalDate startDate, LocalDate endDate) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<Stocktake> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applySiteScope(current, root, cb, predicates);
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (batchId != null) {
                predicates.add(cb.equal(root.get("batchId"), batchId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("stocktakeDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("stocktakeDate"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Stocktake> result = stocktakeRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "stocktakeDate", "id")));
        Map<Long, MaterialArchive> materialMap = materialMap(result.getContent());
        return PageResult.of(result.getContent().stream().map(s -> toStocktakeVo(s, materialMap)).toList(),
                result.getTotalElements(), normalizedPage, normalizedSize);
    }

    @Transactional
    public ReturnVo returnBatch(ReturnCreateRequest request) {
        LoginUser current = scopeService.current();
        // 锁定批次行：并发退货串行化，按已退数量与剩余可退数量判断状态
        MaterialBatch batch = requireBatchForUpdate(request.batchId(), current);
        if ("RETURNED".equals(batch.getStatus())) {
            throw BizException.badRequest("批次已退货");
        }
        if ("PENDING_INBOUND".equals(batch.getStatus())) {
            throw BizException.badRequest("待入库批次不可退货，请先入库或等待检验结论");
        }
        // 退货数量按 NUMERIC(14,3) 归一化，避免数据库四舍五入后与内存比较口径不一致
        BigDecimal quantity = normalizeQuantity(request.quantity());
        Instant returnTime = request.returnTime() == null ? Instant.now() : request.returnTime();
        MaterialReturn materialReturn = new MaterialReturn();
        materialReturn.setTenantId(scopeService.tenantId());
        materialReturn.setSiteId(batch.getSiteId());
        materialReturn.setReturnNo(generateNo("RET-", returnRepository::existsByTenantIdAndReturnNo));
        materialReturn.setBatchId(batch.getId());
        materialReturn.setMaterialId(batch.getMaterialId());
        materialReturn.setSupplierId(batch.getSupplierId());
        materialReturn.setReason(trimToNull(request.reason()));
        materialReturn.setReturnTime(returnTime);
        materialReturn.setRemark(trimToNull(request.remark()));
        materialReturn.setCreatedBy(current.getId());
        materialReturn.setUpdatedBy(current.getId());
        if ("REJECTED".equals(batch.getStatus())) {
            BigDecimal netWeight = normalizeQuantity(safe(batch.getNetWeight()));
            BigDecimal alreadyReturned = normalizeQuantity(
                    safe(returnRepository.sumQuantityByBatch(batch.getTenantId(), batch.getId())));
            BigDecimal remaining = netWeight.subtract(alreadyReturned);
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("批次已全部退货");
            }
            BigDecimal qty = quantity == null ? remaining : quantity;
            if (qty.compareTo(BigDecimal.ZERO) <= 0 || qty.compareTo(remaining) > 0) {
                throw BizException.badRequest("退货数量必须大于 0 且不超过剩余可退数量（剩余 "
                        + remaining.stripTrailingZeros().toPlainString() + "）");
            }
            materialReturn.setQuantity(qty);
            returnRepository.save(materialReturn);
            // 仅当累计已退数量达到批次净重时才置为 RETURNED，部分退货后保持 REJECTED 以支持继续退剩余部分
            if (alreadyReturned.add(qty).compareTo(netWeight) >= 0) {
                batch.setStatus("RETURNED");
                batch.setUpdatedBy(current.getId());
                batchRepository.save(batch);
                markWeighReturned(batch, current);
            }
        } else {
            InventoryStock stock = stockRepository
                    .findByBatchIdForUpdate(batch.getTenantId(), batch.getSiteId(), batch.getId())
                    .orElseThrow(() -> BizException.badRequest("批次库存不存在"));
            BigDecimal available = normalizeQuantity(safe(stock.getQuantity()));
            BigDecimal qty = quantity == null ? available : quantity;
            if (qty.compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("批次无可用库存，退货数量必须大于 0");
            }
            if (qty.compareTo(available) > 0) {
                throw BizException.badRequest("退货数量超过批次库存");
            }
            materialReturn.setQuantity(qty);
            returnRepository.save(materialReturn);
            consume(batch.getSiteId(), batch.getMaterialId(), batch.getId(), qty, "RETURN", "RETURN",
                    materialReturn.getId(), materialReturn.getReturnNo(), returnTime,
                    trimToNull(request.reason()), current);
            InventoryStock after = stockRepository
                    .findByBatchIdForUpdate(batch.getTenantId(), batch.getSiteId(), batch.getId()).orElse(stock);
            if (safe(after.getQuantity()).compareTo(BigDecimal.ZERO) == 0) {
                batch.setStatus("RETURNED");
                batch.setUpdatedBy(current.getId());
                batchRepository.save(batch);
                markWeighReturned(batch, current);
            }
        }
        return toReturnVoList(List.of(materialReturn)).get(0);
    }

    public PageResult<ReturnVo> returnPage(int page, int size, Long materialId, Long supplierId,
                                           Instant startTime, Instant endTime) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MaterialReturn> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            applySiteScope(current, root, cb, predicates);
            if (materialId != null) {
                predicates.add(cb.equal(root.get("materialId"), materialId));
            }
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            if (startTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("returnTime"), startTime));
            }
            if (endTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("returnTime"), endTime));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MaterialReturn> result = returnRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "returnTime", "id")));
        return PageResult.of(toReturnVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    public MaterialBatch requireBatch(Long id, LoginUser current) {
        MaterialBatch batch = batchRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("批次不存在"));
        scopeService.assertSiteAccess(current, batch.getSiteId());
        return batch;
    }

    /**
     * 悲观写锁读取批次（入库、盘点、损耗、退货等状态流转使用）。
     */
    public MaterialBatch requireBatchForUpdate(Long id, LoginUser current) {
        MaterialBatch batch = batchRepository.findByIdAndTenantIdForUpdate(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("批次不存在"));
        scopeService.assertSiteAccess(current, batch.getSiteId());
        return batch;
    }

    private void markWeighReturned(MaterialBatch batch, LoginUser current) {
        // 隐式更新顺序（NO KEY UPDATE）：退货已持有 MaterialBatch -> InventoryStock 锁，
        // 随后更新过磅单状态；全局登记顺序为 Batch -> Stock ->（隐式）WeighRecord。
        WeighRecord weigh = weighRecordRepository.findByIdAndTenantId(batch.getWeighRecordId(), batch.getTenantId())
                .orElse(null);
        if (weigh != null && !"RETURNED".equals(weigh.getStatus())) {
            weigh.setStatus("RETURNED");
            weigh.setUpdatedBy(current.getId());
            weighRecordRepository.save(weigh);
        }
    }

    private MaterialArchive requireMaterial(Long id, LoginUser current) {
        MaterialArchive material = materialRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("材料档案不存在"));
        scopeService.assertSiteAccess(current, material.getSiteId());
        return material;
    }

    private List<BatchAllocation> consume(Long siteId, Long materialId, Long preferredBatchId, BigDecimal quantity,
                                          String bizType, String referenceType, Long referenceId, String referenceNo,
                                          Instant occurredAt, String remark, LoginUser current) {
        quantity = normalizeQuantity(quantity);
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.badRequest("出库数量必须大于 0");
        }
        MaterialArchive material = materialRepository.findByIdAndTenantId(materialId, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("材料档案不存在"));
        List<InventoryStock> rows;
        if (preferredBatchId != null) {
            // 先锁定批次行（已持锁调用方重入；手工指定批次时补齐），再锁库存行，保持 Batch -> Stock 顺序
            batchRepository.findByIdAndTenantIdForUpdate(preferredBatchId, material.getTenantId())
                    .orElseThrow(() -> BizException.badRequest("批次不存在"));
            // 悲观写锁锁定指定批次库存行，防止并发超扣
            InventoryStock stock = stockRepository
                    .findForUpdate(material.getTenantId(), siteId, materialId, preferredBatchId)
                    .orElseThrow(() -> BizException.badRequest("批次库存不存在"));
            rows = List.of(stock);
        } else {
            // FIFO：按批次 ID 升序先锁材料全部批次，再按 batchId 升序锁库存行，避免外键隐式锁死锁
            batchRepository.findByTenantIdAndSiteIdAndMaterialIdOrderByIdAscForUpdate(
                    material.getTenantId(), siteId, materialId);
            // 按 batchId 升序加锁锁定材料全部批次库存，保证 FIFO 扣减与并发操作串行化
            rows = stockRepository.findByMaterialForUpdate(
                    material.getTenantId(), siteId, materialId);
        }
        BigDecimal available = rows.stream().map(s -> safe(s.getQuantity())).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(quantity) < 0) {
            throw BizException.badRequest(String.format("库存不足：材料[%s] 可用 %s %s，需要 %s %s",
                    material.getMaterialName(), available.stripTrailingZeros().toPlainString(), material.getUnit(),
                    quantity.stripTrailingZeros().toPlainString(), material.getUnit()));
        }
        BigDecimal remaining = quantity;
        List<BatchAllocation> allocations = new ArrayList<>();
        for (InventoryStock stock : rows) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal rowQty = safe(stock.getQuantity());
            if (rowQty.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal take = rowQty.min(remaining);
            stock.setQuantity(rowQty.subtract(take));
            stock.setUpdatedBy(current.getId());
            stockRepository.save(stock);
            saveLedger(siteId, materialId, stock.getBatchId(), stock.getBatchNo(), bizType, "OUT", take,
                    referenceType, referenceId, referenceNo, occurredAt, remark, current);
            allocations.add(new BatchAllocation(stock.getBatchId(), stock.getBatchNo(), take));
            remaining = remaining.subtract(take);
        }
        return allocations;
    }

    private void saveLedger(Long siteId, Long materialId, Long batchId, String batchNo, String bizType,
                            String direction, BigDecimal quantity, String referenceType, Long referenceId,
                            String referenceNo, Instant occurredAt, String remark, LoginUser current) {
        StockLedger ledger = new StockLedger();
        ledger.setTenantId(scopeService.tenantId());
        ledger.setSiteId(siteId);
        ledger.setMaterialId(materialId);
        ledger.setBatchId(batchId);
        ledger.setBatchNo(batchNo);
        ledger.setBizType(bizType);
        ledger.setDirection(direction);
        ledger.setQuantity(quantity);
        ledger.setReferenceType(referenceType);
        ledger.setReferenceId(referenceId);
        ledger.setReferenceNo(referenceNo);
        ledger.setOccurredAt(occurredAt == null ? Instant.now() : occurredAt);
        ledger.setRemark(remark);
        ledger.setCreatedBy(current.getId());
        ledger.setUpdatedBy(current.getId());
        ledgerRepository.save(ledger);
    }

    private List<IssueVo> toIssueVoList(List<MaterialIssue> issues) {
        if (issues.isEmpty()) {
            return List.of();
        }
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        issues.stream().map(MaterialIssue::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        return issues.stream().map(i -> {
            MaterialArchive material = materialMap.get(i.getMaterialId());
            return new IssueVo(i.getId(), i.getSiteId(), i.getIssueNo(), i.getIssueType(), i.getTaskId(),
                    i.getRecipeVersionId(), i.getMaterialId(), material == null ? null : material.getMaterialName(),
                    material == null ? null : material.getUnit(), i.getBatchId(), i.getQuantity(),
                    i.getTheoreticalQuantity(), i.getDiffQuantity(), i.getOccurredAt(), i.getRemark(), i.getCreatedAt());
        }).toList();
    }

    private Map<Long, MaterialArchive> materialMap(List<?> source) {
        List<Long> ids = new ArrayList<>();
        for (Object item : source) {
            if (item instanceof Stocktake s && s.getMaterialId() != null) {
                ids.add(s.getMaterialId());
            } else if (item instanceof MaterialReturn r && r.getMaterialId() != null) {
                ids.add(r.getMaterialId());
            }
        }
        return materialRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
    }

    private StocktakeVo toStocktakeVo(Stocktake s, Map<Long, MaterialArchive> materialMap) {
        MaterialArchive material = materialMap.get(s.getMaterialId());
        return new StocktakeVo(s.getId(), s.getSiteId(), s.getStocktakeNo(), s.getBatchId(), s.getBatchNo(),
                s.getMaterialId(), material == null ? null : material.getMaterialName(),
                material == null ? null : material.getUnit(), s.getBookQuantity(), s.getCountedQuantity(),
                s.getDiffQuantity(), s.getResult(), s.getStocktakeDate(), s.getRemark(), s.getCreatedAt());
    }

    private List<ReturnVo> toReturnVoList(List<MaterialReturn> returns) {
        if (returns.isEmpty()) {
            return List.of();
        }
        Map<Long, MaterialArchive> materialMap = materialRepository.findAllById(
                        returns.stream().map(MaterialReturn::getMaterialId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialArchive::getId, Function.identity()));
        Map<Long, Supplier> supplierMap = supplierRepository.findAllById(
                        returns.stream().map(MaterialReturn::getSupplierId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Supplier::getId, Function.identity()));
        Map<Long, MaterialBatch> batchMap = batchRepository.findAllById(
                        returns.stream().map(MaterialReturn::getBatchId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(MaterialBatch::getId, Function.identity()));
        return returns.stream().map(r -> {
            MaterialArchive material = materialMap.get(r.getMaterialId());
            Supplier supplier = supplierMap.get(r.getSupplierId());
            MaterialBatch batch = batchMap.get(r.getBatchId());
            return new ReturnVo(r.getId(), r.getSiteId(), r.getReturnNo(), r.getBatchId(),
                    batch == null ? null : batch.getBatchNo(), r.getMaterialId(),
                    material == null ? null : material.getMaterialName(), material == null ? null : material.getUnit(),
                    r.getSupplierId(), supplier == null ? null : supplier.getName(), r.getQuantity(),
                    r.getReason(), r.getReturnTime(), r.getRemark(), r.getCreatedAt());
        }).toList();
    }

    private void applySiteScope(LoginUser current, jakarta.persistence.criteria.Root<?> root,
                                jakarta.persistence.criteria.CriteriaBuilder cb, List<Predicate> predicates) {
        if (!current.isAllScope()) {
            predicates.add(current.getSiteId() == null ? cb.disjunction()
                    : cb.equal(root.get("siteId"), current.getSiteId()));
        }
    }

    private BigDecimal kgToArchiveUnit(BigDecimal kg, String unit) {
        String normalized = unit == null ? "" : unit.trim().toLowerCase();
        BigDecimal factor;
        if ("kg".equals(normalized) || "千克".equals(normalized) || "公斤".equals(normalized)) {
            factor = BigDecimal.ONE;
        } else if ("吨".equals(normalized) || "t".equals(normalized) || "ton".equals(normalized)) {
            factor = THOUSAND;
        } else {
            throw BizException.badRequest("材料计量单位[" + unit + "]不支持自动倒冲换算，请使用手工领用");
        }
        return kg.divide(factor, 3, RoundingMode.HALF_UP);
    }

    private interface ExistsChecker {
        boolean exists(Long tenantId, String no);
    }

    private String generateNo(String prefix, ExistsChecker checker) {
        long tenantId = scopeService.tenantId();
        for (int i = 0; i < 5; i++) {
            String candidate = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!checker.exists(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成单号失败，请重试");
    }

    private String generateIssueNo() {
        long tenantId = scopeService.tenantId();
        for (int i = 0; i < 5; i++) {
            String candidate = "ISS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!issueRepository.existsByTenantIdAndIssueNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成领用单号失败，请重试");
    }

    /**
     * 按数据库 NUMERIC(14,3) 精度归一化数量（四舍五入保留 3 位小数），
     * 保证内存比较、流水与持久化值一致。
     */
    private BigDecimal normalizeQuantity(BigDecimal value) {
        return value == null ? null : value.setScale(3, RoundingMode.HALF_UP);
    }

    private BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record BackflushLine(MaterialArchive material, BigDecimal theoretical, BigDecimal actual) {
    }

    private record BatchAllocation(Long batchId, String batchNo, BigDecimal quantity) {
    }
}
