package com.concrete.platform.modules.m3.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.dto.ConversionDtos.ConversionItemVo;
import com.concrete.platform.modules.m3.dto.ConversionDtos.ConversionRequest;
import com.concrete.platform.modules.m3.dto.ConversionDtos.ConversionVo;
import com.concrete.platform.modules.m3.dto.ConversionDtos.CostItemVo;
import com.concrete.platform.modules.m3.dto.ConversionDtos.CostVo;
import com.concrete.platform.modules.m3.dto.ConversionDtos.MoistureOverride;
import com.concrete.platform.modules.m3.entity.MaterialPrice;
import com.concrete.platform.modules.m3.entity.MixRecipe;
import com.concrete.platform.modules.m3.entity.MixRecipeItem;
import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import com.concrete.platform.modules.m3.repository.MaterialPriceRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeItemRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeVersionRepository;
import com.concrete.platform.modules.system.SystemConstants;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 配合比换算、按方量算料与材料成本测算。
 * <p>
 * 换算假设：
 * 1. 含水率仅作用于非水材料（类型 WATER 以外的材料），砂石等湿料施工用量 = 理论用量 × (1 + 含水率%)；
 * 2. 施工用水量 = 理论用水量 - Σ(非水材料理论用量 × 含水率%)，若为负则拒绝计算；
 * 3. 含损耗施工用量 = 施工用量 × (1 + 损耗率%)，按方量总用量 = 含损耗施工用量 × 方量；
 * 4. Q-09 成本口径未定：单方材料成本仅按“理论用量 × (1 + 损耗率) ÷ 1000 × 参考单价(元/吨)”测算，
 *    不含人工、能耗、折旧、运输、税费与含水率折算；未维护参考单价的材料列入 missingPriceMaterials。
 */
@Service
public class ConversionService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    private final MixRecipeRepository recipeRepository;
    private final MixRecipeVersionRepository versionRepository;
    private final MixRecipeItemRepository itemRepository;
    private final MaterialPriceRepository priceRepository;
    private final M3ScopeService scopeService;

    public ConversionService(MixRecipeRepository recipeRepository,
                             MixRecipeVersionRepository versionRepository,
                             MixRecipeItemRepository itemRepository,
                             MaterialPriceRepository priceRepository,
                             M3ScopeService scopeService) {
        this.recipeRepository = recipeRepository;
        this.versionRepository = versionRepository;
        this.itemRepository = itemRepository;
        this.priceRepository = priceRepository;
        this.scopeService = scopeService;
    }

    public ConversionVo convert(Long versionId, ConversionRequest request) {
        VersionRecipe pair = requireVersionAndRecipe(versionId);
        MixRecipeVersion version = pair.version();
        MixRecipe recipe = pair.recipe();
        List<MixRecipeItem> items = itemRepository.findByVersionIdOrderBySortOrderAscIdAsc(versionId);
        if (items.isEmpty()) {
            throw BizException.badRequest("配方明细为空，无法换算");
        }
        Map<String, BigDecimal> overrides = new HashMap<>();
        if (request.moistureOverrides() != null) {
            Set<String> names = items.stream().map(MixRecipeItem::getMaterialName).collect(Collectors.toSet());
            for (MoistureOverride override : request.moistureOverrides()) {
                String name = override.materialName().trim();
                if (!names.contains(name)) {
                    throw BizException.badRequest("配方中不存在材料：" + name);
                }
                overrides.put(name, override.moistureContent());
            }
        }
        Map<String, MaterialPrice> priceMap = loadPriceMap(recipe);

        BigDecimal moistureWater = BigDecimal.ZERO;
        BigDecimal theoreticalWater = BigDecimal.ZERO;
        for (MixRecipeItem item : items) {
            if (isWater(item)) {
                theoreticalWater = theoreticalWater.add(item.getTheoreticalDosage());
            } else {
                BigDecimal moisture = effectiveMoisture(item, overrides);
                moistureWater = moistureWater.add(item.getTheoreticalDosage().multiply(moisture)
                        .divide(HUNDRED, 6, RoundingMode.HALF_UP));
            }
        }
        BigDecimal constructionWater = theoreticalWater.subtract(moistureWater);
        if (constructionWater.compareTo(BigDecimal.ZERO) < 0) {
            throw BizException.badRequest("含水率折算后施工用水量为负，请检查含水率或理论用水量");
        }
        BigDecimal volume = request.volume();
        List<ConversionItemVo> itemVos = new ArrayList<>();
        Set<String> missingPriceMaterials = new LinkedHashSet<>();
        BigDecimal costSum = BigDecimal.ZERO;
        for (MixRecipeItem item : items) {
            boolean water = isWater(item);
            BigDecimal moisture = water ? BigDecimal.ZERO : effectiveMoisture(item, overrides);
            BigDecimal loss = item.getLossRate() == null ? BigDecimal.ZERO : item.getLossRate();
            BigDecimal constructionDosage = water
                    ? constructionWater
                    : item.getTheoreticalDosage().multiply(
                            BigDecimal.ONE.add(moisture.divide(HUNDRED, 6, RoundingMode.HALF_UP)));
            BigDecimal lossFactor = BigDecimal.ONE.add(loss.divide(HUNDRED, 6, RoundingMode.HALF_UP));
            BigDecimal dosageWithLoss = constructionDosage.multiply(lossFactor);
            BigDecimal totalDosage = dosageWithLoss.multiply(volume).setScale(3, RoundingMode.HALF_UP);

            // 单方材料成本：理论用量 × (1 + 损耗率) ÷ 1000 × 参考单价（元/吨）
            BigDecimal costDosage = item.getTheoreticalDosage().multiply(lossFactor);
            MaterialPrice price = priceMap.get(item.getMaterialName());
            BigDecimal unitPrice = price == null ? null : price.getUnitPrice();
            BigDecimal costPerM3 = null;
            if (unitPrice != null) {
                BigDecimal cost = costDosage.multiply(unitPrice).divide(THOUSAND, 8, RoundingMode.HALF_UP);
                costSum = costSum.add(cost);
                costPerM3 = cost.setScale(4, RoundingMode.HALF_UP);
            } else {
                missingPriceMaterials.add(item.getMaterialName());
            }
            itemVos.add(new ConversionItemVo(item.getMaterialName(), item.getMaterialType(),
                    item.getTheoreticalDosage(), moisture.setScale(3, RoundingMode.HALF_UP),
                    loss.setScale(3, RoundingMode.HALF_UP),
                    constructionDosage.setScale(3, RoundingMode.HALF_UP),
                    dosageWithLoss.setScale(3, RoundingMode.HALF_UP), totalDosage,
                    unitPrice, costPerM3));
        }
        BigDecimal totalCostPerM3 = costSum.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCost = totalCostPerM3.multiply(volume).setScale(2, RoundingMode.HALF_UP);
        return new ConversionVo(version.getId(), recipe.getId(), recipe.getCode(), recipe.getName(),
                version.getVersionNo(), recipe.getStrengthGrade(), volume, itemVos, totalCostPerM3, totalCost,
                new ArrayList<>(missingPriceMaterials));
    }

    public CostVo cost(Long versionId) {
        VersionRecipe pair = requireVersionAndRecipe(versionId);
        MixRecipeVersion version = pair.version();
        MixRecipe recipe = pair.recipe();
        List<MixRecipeItem> items = itemRepository.findByVersionIdOrderBySortOrderAscIdAsc(versionId);
        if (items.isEmpty()) {
            throw BizException.badRequest("配方明细为空，无法测算成本");
        }
        Map<String, MaterialPrice> priceMap = loadPriceMap(recipe);
        List<CostItemVo> itemVos = new ArrayList<>();
        Set<String> missingPriceMaterials = new LinkedHashSet<>();
        BigDecimal costSum = BigDecimal.ZERO;
        for (MixRecipeItem item : items) {
            BigDecimal loss = item.getLossRate() == null ? BigDecimal.ZERO : item.getLossRate();
            BigDecimal lossFactor = BigDecimal.ONE.add(loss.divide(HUNDRED, 6, RoundingMode.HALF_UP));
            BigDecimal dosageWithLoss = item.getTheoreticalDosage().multiply(lossFactor);
            MaterialPrice price = priceMap.get(item.getMaterialName());
            BigDecimal unitPrice = price == null ? null : price.getUnitPrice();
            BigDecimal costPerM3 = null;
            if (unitPrice != null) {
                BigDecimal cost = dosageWithLoss.multiply(unitPrice).divide(THOUSAND, 8, RoundingMode.HALF_UP);
                costSum = costSum.add(cost);
                costPerM3 = cost.setScale(4, RoundingMode.HALF_UP);
            } else {
                missingPriceMaterials.add(item.getMaterialName());
            }
            itemVos.add(new CostItemVo(item.getMaterialName(), item.getMaterialType(),
                    dosageWithLoss.setScale(3, RoundingMode.HALF_UP), unitPrice, costPerM3));
        }
        return new CostVo(version.getId(), recipe.getId(), recipe.getCode(), recipe.getName(),
                version.getVersionNo(), recipe.getStrengthGrade(), costSum.setScale(2, RoundingMode.HALF_UP),
                itemVos, new ArrayList<>(missingPriceMaterials));
    }

    private record VersionRecipe(MixRecipeVersion version, MixRecipe recipe) {
    }

    private VersionRecipe requireVersionAndRecipe(Long versionId) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        MixRecipeVersion version = versionRepository.findByIdAndTenantId(versionId, tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(version.getRecipeId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        scopeService.assertSiteAccess(current, recipe.getSiteId());
        return new VersionRecipe(version, recipe);
    }

    private Map<String, MaterialPrice> loadPriceMap(MixRecipe recipe) {
        return priceRepository.findByTenantIdAndSiteIdOrderByMaterialNameAsc(recipe.getTenantId(), recipe.getSiteId())
                .stream()
                .filter(p -> SystemConstants.STATUS_ENABLED.equals(p.getStatus()))
                .collect(Collectors.toMap(MaterialPrice::getMaterialName, Function.identity(), (a, b) -> a));
    }

    private boolean isWater(MixRecipeItem item) {
        return "WATER".equals(item.getMaterialType());
    }

    private BigDecimal effectiveMoisture(MixRecipeItem item, Map<String, BigDecimal> overrides) {
        BigDecimal moisture = overrides.get(item.getMaterialName());
        if (moisture == null) {
            moisture = item.getMoistureContent();
        }
        return moisture == null ? BigDecimal.ZERO : moisture;
    }
}
