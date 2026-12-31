package com.concrete.platform.modules.m3.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeCreateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeDetailVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeItemRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeItemVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeOption;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeUpdateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionCreateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionOption;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionUpdateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.ReviewRequest;
import com.concrete.platform.modules.m3.entity.MixRecipe;
import com.concrete.platform.modules.m3.entity.MixRecipeItem;
import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import com.concrete.platform.modules.m3.repository.MixRecipeItemRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeVersionRepository;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class RecipeService {

    private final MixRecipeRepository recipeRepository;
    private final MixRecipeVersionRepository versionRepository;
    private final MixRecipeItemRepository itemRepository;
    private final MaterialArchiveRepository materialArchiveRepository;
    private final M3ScopeService scopeService;

    public RecipeService(MixRecipeRepository recipeRepository,
                         MixRecipeVersionRepository versionRepository,
                         MixRecipeItemRepository itemRepository,
                         MaterialArchiveRepository materialArchiveRepository,
                         M3ScopeService scopeService) {
        this.recipeRepository = recipeRepository;
        this.versionRepository = versionRepository;
        this.itemRepository = itemRepository;
        this.materialArchiveRepository = materialArchiveRepository;
        this.scopeService = scopeService;
    }

    public PageResult<RecipeVo> page(int page, int size, String keyword, String strengthGrade, String slump,
                                     String impermeabilityGrade, String status) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<MixRecipe> spec = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)
                ));
            }
            if (StringUtils.hasText(strengthGrade)) {
                predicates.add(cb.equal(root.get("strengthGrade"), strengthGrade.trim()));
            }
            if (StringUtils.hasText(slump)) {
                predicates.add(cb.equal(root.get("slump"), slump.trim()));
            }
            if (StringUtils.hasText(impermeabilityGrade)) {
                predicates.add(cb.equal(root.get("impermeabilityGrade"), impermeabilityGrade.trim()));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<MixRecipe> result = recipeRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize, Sort.by(Sort.Direction.DESC, "id")));
        List<MixRecipe> recipes = result.getContent();
        Map<Long, List<MixRecipeVersion>> versionMap = new HashMap<>();
        if (!recipes.isEmpty()) {
            versionRepository.findByRecipeIdInOrderByRecipeIdAscVersionNoDesc(
                            recipes.stream().map(MixRecipe::getId).toList())
                    .forEach(v -> versionMap.computeIfAbsent(v.getRecipeId(), k -> new ArrayList<>()).add(v));
        }
        List<RecipeVo> list = recipes.stream()
                .map(r -> toRecipeVo(r, versionMap.getOrDefault(r.getId(), List.of())))
                .toList();
        return PageResult.of(list, result.getTotalElements(), normalizedPage, normalizedSize);
    }

    public RecipeDetailVo detail(Long id) {
        LoginUser current = scopeService.current();
        MixRecipe recipe = requireAccessibleRecipe(id, current);
        List<MixRecipeVersion> versions = versionRepository.findByRecipeIdOrderByVersionNoDesc(id);
        Map<Long, List<MixRecipeItem>> itemMap = new HashMap<>();
        if (!versions.isEmpty()) {
            itemRepository.findByVersionIdInOrderByVersionIdAscSortOrderAscIdAsc(
                            versions.stream().map(MixRecipeVersion::getId).toList())
                    .forEach(item -> itemMap.computeIfAbsent(item.getVersionId(), k -> new ArrayList<>()).add(item));
        }
        List<RecipeVersionVo> versionVos = versions.stream()
                .map(v -> new RecipeVersionVo(v.getId(), v.getRecipeId(), v.getVersionNo(), v.getStatus(),
                        v.getChangeNote(), v.getSubmittedBy(), v.getSubmittedAt(), v.getReviewedBy(),
                        v.getReviewedAt(), v.getReviewComment(), v.getEffectiveAt(), v.getExpiredAt(),
                        v.getRemark(), v.getCreatedAt(),
                        itemMap.getOrDefault(v.getId(), List.of()).stream().map(this::toItemVo).toList()))
                .toList();
        return new RecipeDetailVo(toRecipeVo(recipe, versions), versionVos);
    }

    public List<RecipeOption> options() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        return recipeRepository.findByTenantIdOrderByIdAsc(tenantId).stream()
                .filter(r -> scopeService.canAccess(current, r.getSiteId()))
                .map(r -> new RecipeOption(r.getId(), r.getCode(), r.getName(), r.getStrengthGrade(),
                        r.getSlump(), r.getImpermeabilityGrade()))
                .toList();
    }

    public List<RecipeVersionOption> versionOptions() {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Map<Long, MixRecipe> recipeMap = new HashMap<>();
        recipeRepository.findByTenantIdOrderByIdAsc(tenantId)
                .forEach(r -> recipeMap.put(r.getId(), r));
        return versionRepository.findByTenantIdOrderByRecipeIdAscVersionNoDesc(tenantId).stream()
                .filter(v -> {
                    MixRecipe recipe = recipeMap.get(v.getRecipeId());
                    return recipe != null && scopeService.canAccess(current, recipe.getSiteId());
                })
                .map(v -> {
                    MixRecipe recipe = recipeMap.get(v.getRecipeId());
                    return new RecipeVersionOption(recipe.getId(), recipe.getCode(), recipe.getName(),
                            v.getId(), v.getVersionNo(), v.getStatus(), recipe.getStrengthGrade());
                })
                .toList();
    }

    @Transactional
    public RecipeDetailVo create(RecipeCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        String code = request.code().trim();
        if (recipeRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw BizException.conflict("配方编码已存在");
        }
        List<NormalizedItem> items = normalizeItems(request.items());
        Long siteId = scopeService.resolveSiteId(current, request.siteId());
        // 锁定涉及的已存在材料档案行，与 M4 材料改名校验串行化，消除 TOCTOU 窗口
        lockMaterialArchives(tenantId, siteId, items);
        MixRecipe recipe = new MixRecipe();
        recipe.setTenantId(tenantId);
        recipe.setSiteId(siteId);
        recipe.setCode(code);
        recipe.setName(request.name().trim());
        recipe.setStrengthGrade(request.strengthGrade().trim());
        recipe.setSlump(trimToNull(request.slump()));
        recipe.setImpermeabilityGrade(trimToNull(request.impermeabilityGrade()));
        recipe.setUsageScenario(trimToNull(request.usageScenario()));
        recipe.setStatus(validateStatus(request.status()));
        recipe.setRemark(trimToNull(request.remark()));
        recipe.setCreatedBy(current.getId());
        recipe.setUpdatedBy(current.getId());
        recipeRepository.save(recipe);

        MixRecipeVersion version = new MixRecipeVersion();
        version.setTenantId(tenantId);
        version.setRecipeId(recipe.getId());
        version.setVersionNo(1);
        version.setStatus(M3Constants.VERSION_DRAFT);
        String changeNote = trimToNull(request.changeNote());
        version.setChangeNote(changeNote == null ? "初始版本" : changeNote);
        version.setCreatedBy(current.getId());
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        saveItems(version.getId(), tenantId, items, current.getId());
        return detail(recipe.getId());
    }

    @Transactional
    public RecipeDetailVo updateRecipe(Long id, RecipeUpdateRequest request) {
        LoginUser current = scopeService.current();
        MixRecipe recipe = requireAccessibleRecipe(id, current);
        recipe.setName(request.name().trim());
        recipe.setStrengthGrade(request.strengthGrade().trim());
        recipe.setSlump(trimToNull(request.slump()));
        recipe.setImpermeabilityGrade(trimToNull(request.impermeabilityGrade()));
        recipe.setUsageScenario(trimToNull(request.usageScenario()));
        recipe.setStatus(validateStatus(request.status()));
        recipe.setRemark(trimToNull(request.remark()));
        recipe.setUpdatedBy(current.getId());
        recipeRepository.save(recipe);
        return detail(id);
    }

    @Transactional
    public RecipeDetailVo updateVersion(Long versionId, RecipeVersionUpdateRequest request) {
        LoginUser current = scopeService.current();
        MixRecipeVersion version = requireAccessibleVersion(versionId, current);
        if (!M3Constants.VERSION_DRAFT.equals(version.getStatus())) {
            throw BizException.badRequest("仅草稿版本可编辑，已提交/生效/失效版本不可覆盖");
        }
        List<NormalizedItem> items = normalizeItems(request.items());
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(version.getRecipeId(), version.getTenantId())
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        lockMaterialArchives(version.getTenantId(), recipe.getSiteId(), items);
        syncItems(version.getId(), version.getTenantId(), items, current.getId());
        if (request.changeNote() != null) {
            version.setChangeNote(trimToNull(request.changeNote()));
        }
        if (request.remark() != null) {
            version.setRemark(trimToNull(request.remark()));
        }
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        return detail(version.getRecipeId());
    }

    @Transactional
    public RecipeDetailVo createVersion(Long recipeId, RecipeVersionCreateRequest request) {
        LoginUser current = scopeService.current();
        MixRecipe recipe = requireAccessibleRecipe(recipeId, current);
        // 锁定配方行：同配方并发新建版本串行化，避免版本号冲突
        recipeRepository.findByIdAndTenantIdForUpdate(recipeId, recipe.getTenantId());
        MixRecipeVersion latest = versionRepository.findFirstByRecipeIdOrderByVersionNoDesc(recipeId).orElse(null);
        int nextNo = latest == null ? 1 : latest.getVersionNo() + 1;
        List<NormalizedItem> items;
        if (request.items() != null && !request.items().isEmpty()) {
            items = normalizeItems(request.items());
        } else if (latest != null) {
            items = itemRepository.findByVersionIdOrderBySortOrderAscIdAsc(latest.getId()).stream()
                    .map(i -> new NormalizedItem(i.getMaterialName(), i.getMaterialCode(), i.getMaterialType(),
                            i.getTheoreticalDosage(), i.getMoistureContent(), i.getLossRate(),
                            i.getSortOrder(), i.getRemark()))
                    .toList();
        } else {
            throw BizException.badRequest("首版本必须填写配方明细");
        }
        lockMaterialArchives(recipe.getTenantId(), recipe.getSiteId(), items);
        MixRecipeVersion version = new MixRecipeVersion();
        version.setTenantId(recipe.getTenantId());
        version.setRecipeId(recipeId);
        version.setVersionNo(nextNo);
        version.setStatus(M3Constants.VERSION_DRAFT);
        String changeNote = trimToNull(request.changeNote());
        if (changeNote == null) {
            changeNote = latest == null ? "初始版本" : "基于 V" + latest.getVersionNo() + " 调整";
        }
        version.setChangeNote(changeNote);
        version.setRemark(trimToNull(request.remark()));
        version.setCreatedBy(current.getId());
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        saveItems(version.getId(), recipe.getTenantId(), items, current.getId());
        return detail(recipeId);
    }

    @Transactional
    public RecipeDetailVo submit(Long versionId) {
        LoginUser current = scopeService.current();
        MixRecipeVersion version = requireAccessibleVersion(versionId, current);
        if (!M3Constants.VERSION_DRAFT.equals(version.getStatus())) {
            throw BizException.badRequest("仅草稿版本可提交审核");
        }
        if (itemRepository.findByVersionIdOrderBySortOrderAscIdAsc(versionId).isEmpty()) {
            throw BizException.badRequest("配方明细不能为空");
        }
        version.setStatus(M3Constants.VERSION_PENDING_REVIEW);
        version.setSubmittedBy(current.getId());
        version.setSubmittedAt(Instant.now());
        version.setReviewedBy(null);
        version.setReviewedAt(null);
        version.setReviewComment(null);
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        return detail(version.getRecipeId());
    }

    @Transactional
    public RecipeDetailVo approve(Long versionId, ReviewRequest request) {
        LoginUser current = scopeService.current();
        MixRecipeVersion version = requireAccessibleVersion(versionId, current);
        if (!M3Constants.VERSION_PENDING_REVIEW.equals(version.getStatus())) {
            throw BizException.badRequest("仅待审版本可审批生效");
        }
        // 配方行锁已在 requireAccessibleVersion 中按 配方 -> 版本 顺序获取，同配方多版本审批/失效串行化
        Instant now = Instant.now();
        List<MixRecipeVersion> versions = versionRepository.findByRecipeIdOrderByVersionNoDesc(version.getRecipeId());
        for (MixRecipeVersion other : versions) {
            if (!Objects.equals(other.getId(), version.getId())
                    && M3Constants.VERSION_EFFECTIVE.equals(other.getStatus())) {
                other.setStatus(M3Constants.VERSION_EXPIRED);
                other.setExpiredAt(now);
                other.setUpdatedBy(current.getId());
                versionRepository.save(other);
            }
        }
        version.setStatus(M3Constants.VERSION_EFFECTIVE);
        version.setEffectiveAt(now);
        version.setReviewedBy(current.getId());
        version.setReviewedAt(now);
        version.setReviewComment(trimToNull(request == null ? null : request.comment()));
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        return detail(version.getRecipeId());
    }

    @Transactional
    public RecipeDetailVo reject(Long versionId, ReviewRequest request) {
        LoginUser current = scopeService.current();
        MixRecipeVersion version = requireAccessibleVersion(versionId, current);
        if (!M3Constants.VERSION_PENDING_REVIEW.equals(version.getStatus())) {
            throw BizException.badRequest("仅待审版本可驳回");
        }
        version.setStatus(M3Constants.VERSION_DRAFT);
        version.setReviewedBy(current.getId());
        version.setReviewedAt(Instant.now());
        version.setReviewComment(trimToNull(request == null ? null : request.comment()));
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        return detail(version.getRecipeId());
    }

    @Transactional
    public RecipeDetailVo expire(Long versionId) {
        LoginUser current = scopeService.current();
        MixRecipeVersion version = requireAccessibleVersion(versionId, current);
        if (!M3Constants.VERSION_EFFECTIVE.equals(version.getStatus())) {
            throw BizException.badRequest("仅生效中版本可失效");
        }
        // 配方行锁已在 requireAccessibleVersion 中按 配方 -> 版本 顺序获取，与审批/失效串行化
        version.setStatus(M3Constants.VERSION_EXPIRED);
        version.setExpiredAt(Instant.now());
        version.setUpdatedBy(current.getId());
        versionRepository.save(version);
        return detail(version.getRecipeId());
    }

    public MixRecipe requireAccessibleRecipe(Long id, LoginUser current) {
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        scopeService.assertSiteAccess(current, recipe.getSiteId());
        return recipe;
    }

    public MixRecipeVersion requireAccessibleVersion(Long versionId, LoginUser current) {
        // 统一锁顺序：先锁配方聚合根（MixRecipe），再锁版本行（MixRecipeVersion），
        // 避免「审批 V2」与「失效 V1」等跨版本操作反向持锁导致数据库死锁。
        long tenantId = scopeService.tenantId();
        // 使用标量投影查询配方 ID，避免提前把版本实体载入持久化上下文导致加锁后状态不刷新
        Long recipeId = versionRepository.findRecipeIdByIdAndTenantId(versionId, tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
        MixRecipe recipe = recipeRepository.findByIdAndTenantIdForUpdate(recipeId, tenantId)
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        scopeService.assertSiteAccess(current, recipe.getSiteId());
        return versionRepository.findByIdAndTenantIdForUpdate(versionId, tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
    }

    private record NormalizedItem(String materialName, String materialCode, String materialType,
                                  BigDecimal theoreticalDosage, BigDecimal moistureContent, BigDecimal lossRate,
                                  Integer sortOrder, String remark) {
    }

    private List<NormalizedItem> normalizeItems(List<RecipeItemRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw BizException.badRequest("至少需要一条配方明细");
        }
        Map<String, NormalizedItem> map = new LinkedHashMap<>();
        int waterCount = 0;
        int index = 0;
        for (RecipeItemRequest req : requests) {
            String name = req.materialName() == null ? "" : req.materialName().trim();
            if (name.isEmpty()) {
                throw BizException.badRequest("材料名称不能为空");
            }
            if (map.containsKey(name)) {
                throw BizException.badRequest("材料名称不能重复：" + name);
            }
            String type = StringUtils.hasText(req.materialType()) ? req.materialType().trim().toUpperCase() : "OTHER";
            if (!M3Constants.MATERIAL_TYPES.contains(type)) {
                throw BizException.badRequest("无效的材料类型：" + req.materialType());
            }
            if ("WATER".equals(type)) {
                waterCount++;
                if (waterCount > 1) {
                    throw BizException.badRequest("配方中最多只能有一种水材料（WATER）");
                }
            }
            BigDecimal dosage = req.theoreticalDosage();
            if (dosage == null || dosage.compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("材料[" + name + "]理论用量必须大于 0");
            }
            BigDecimal moisture = req.moistureContent() == null ? BigDecimal.ZERO : req.moistureContent();
            if (moisture.compareTo(BigDecimal.ZERO) < 0 || moisture.compareTo(new BigDecimal("100")) > 0) {
                throw BizException.badRequest("材料[" + name + "]含水率需在 0-100 之间");
            }
            BigDecimal loss = req.lossRate() == null ? BigDecimal.ZERO : req.lossRate();
            if (loss.compareTo(BigDecimal.ZERO) < 0 || loss.compareTo(new BigDecimal("100")) > 0) {
                throw BizException.badRequest("材料[" + name + "]损耗率需在 0-100 之间");
            }
            // 与库表 NUMERIC 精度对齐（theoretical_dosage 14,3；moisture_content/loss_rate 8,3）
            dosage = dosage.setScale(3, RoundingMode.HALF_UP);
            moisture = moisture.setScale(3, RoundingMode.HALF_UP);
            loss = loss.setScale(3, RoundingMode.HALF_UP);
            int sortOrder = req.sortOrder() == null ? index : req.sortOrder();
            map.put(name, new NormalizedItem(name, trimToNull(req.materialCode()), type, dosage, moisture, loss,
                    sortOrder, trimToNull(req.remark())));
            index++;
        }
        return new ArrayList<>(map.values());
    }

    /**
     * 按材料名称升序锁定已存在的材料档案行，避免与 M4 材料改名/改单位校验并发冲突。
     */
    private void lockMaterialArchives(long tenantId, Long siteId, List<NormalizedItem> items) {
        if (siteId == null) {
            return;
        }
        items.stream().map(NormalizedItem::materialName).distinct().sorted()
                .forEach(name -> materialArchiveRepository.findForUpdateByName(tenantId, siteId, name));
    }

    private void saveItems(Long versionId, long tenantId, List<NormalizedItem> items, Long operatorId) {
        for (NormalizedItem item : items) {
            MixRecipeItem entity = buildItem(versionId, tenantId, item, operatorId);
            itemRepository.save(entity);
        }
    }

    /**
     * 按材料名称比对同步草稿明细，避免整批删除重建导致同材料名称唯一约束冲突。
     */
    private void syncItems(Long versionId, long tenantId, List<NormalizedItem> items, Long operatorId) {
        List<MixRecipeItem> existing = itemRepository.findByVersionIdOrderBySortOrderAscIdAsc(versionId);
        Map<String, MixRecipeItem> existingMap = new LinkedHashMap<>();
        for (MixRecipeItem item : existing) {
            existingMap.put(item.getMaterialName(), item);
        }
        List<Long> keptIds = new ArrayList<>();
        for (NormalizedItem item : items) {
            MixRecipeItem matched = existingMap.get(item.materialName());
            if (matched != null) {
                applyItem(matched, item, operatorId);
                itemRepository.save(matched);
                keptIds.add(matched.getId());
            } else {
                MixRecipeItem created = buildItem(versionId, tenantId, item, operatorId);
                itemRepository.save(created);
            }
        }
        for (MixRecipeItem item : existing) {
            if (!keptIds.contains(item.getId())) {
                itemRepository.delete(item);
            }
        }
    }

    private MixRecipeItem buildItem(Long versionId, long tenantId, NormalizedItem item, Long operatorId) {
        MixRecipeItem entity = new MixRecipeItem();
        entity.setTenantId(tenantId);
        entity.setVersionId(versionId);
        applyItem(entity, item, operatorId);
        entity.setCreatedBy(operatorId);
        return entity;
    }

    private void applyItem(MixRecipeItem entity, NormalizedItem item, Long operatorId) {
        entity.setMaterialName(item.materialName());
        entity.setMaterialCode(item.materialCode());
        entity.setMaterialType(item.materialType());
        entity.setTheoreticalDosage(item.theoreticalDosage());
        entity.setMoistureContent(item.moistureContent());
        entity.setLossRate(item.lossRate());
        entity.setSortOrder(item.sortOrder());
        entity.setRemark(item.remark());
        entity.setUpdatedBy(operatorId);
    }

    private RecipeVo toRecipeVo(MixRecipe recipe, List<MixRecipeVersion> versions) {
        MixRecipeVersion latest = versions.stream()
                .max((a, b) -> Integer.compare(a.getVersionNo(), b.getVersionNo()))
                .orElse(null);
        MixRecipeVersion effective = versions.stream()
                .filter(v -> M3Constants.VERSION_EFFECTIVE.equals(v.getStatus()))
                .max((a, b) -> Integer.compare(a.getVersionNo(), b.getVersionNo()))
                .orElse(null);
        return new RecipeVo(recipe.getId(), recipe.getSiteId(), recipe.getCode(), recipe.getName(),
                recipe.getStrengthGrade(), recipe.getSlump(), recipe.getImpermeabilityGrade(),
                recipe.getUsageScenario(), recipe.getStatus(), recipe.getRemark(), recipe.getCreatedAt(),
                latest == null ? null : latest.getId(), latest == null ? null : latest.getVersionNo(),
                latest == null ? null : latest.getStatus(),
                effective == null ? null : effective.getId(), effective == null ? null : effective.getVersionNo());
    }

    private RecipeItemVo toItemVo(MixRecipeItem item) {
        return new RecipeItemVo(item.getId(), item.getMaterialName(), item.getMaterialCode(), item.getMaterialType(),
                item.getTheoreticalDosage(), item.getMoistureContent(), item.getLossRate(), item.getSortOrder(),
                item.getRemark());
    }

    private String validateStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : SystemConstants.STATUS_ENABLED;
        if (!SystemConstants.STATUSES.contains(normalized)) {
            throw BizException.badRequest("无效的状态值");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
