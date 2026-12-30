package com.concrete.platform.modules.m3.service;

import com.concrete.platform.common.BizException;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.security.LoginUser;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialConclusionRequest;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialCreateRequest;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialVo;
import com.concrete.platform.modules.m3.entity.MixRecipe;
import com.concrete.platform.modules.m3.entity.MixRecipeVersion;
import com.concrete.platform.modules.m3.entity.TrialMix;
import com.concrete.platform.modules.m3.repository.MixRecipeRepository;
import com.concrete.platform.modules.m3.repository.MixRecipeVersionRepository;
import com.concrete.platform.modules.m3.repository.TrialMixRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TrialService {

    private final TrialMixRepository trialRepository;
    private final MixRecipeRepository recipeRepository;
    private final MixRecipeVersionRepository versionRepository;
    private final M3ScopeService scopeService;

    public TrialService(TrialMixRepository trialRepository,
                        MixRecipeRepository recipeRepository,
                        MixRecipeVersionRepository versionRepository,
                        M3ScopeService scopeService) {
        this.trialRepository = trialRepository;
        this.recipeRepository = recipeRepository;
        this.versionRepository = versionRepository;
        this.scopeService = scopeService;
    }

    public PageResult<TrialVo> page(int page, int size, String keyword, Long recipeId, String conclusion,
                                    LocalDate startDate, LocalDate endDate) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        Specification<TrialMix> spec = (root, query, cb) -> {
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
                        cb.like(cb.lower(root.get("trialNo")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("materialBatches"), "")), pattern)
                ));
            }
            if (recipeId != null) {
                predicates.add(cb.equal(root.get("recipeId"), recipeId));
            }
            if (StringUtils.hasText(conclusion)) {
                predicates.add(cb.equal(root.get("conclusion"), conclusion.trim().toUpperCase()));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("trialDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("trialDate"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<TrialMix> result = trialRepository.findAll(spec,
                PageRequest.of(normalizedPage - 1, normalizedSize,
                        Sort.by(Sort.Direction.DESC, "trialDate", "id")));
        return PageResult.of(toVoList(result.getContent()), result.getTotalElements(),
                normalizedPage, normalizedSize);
    }

    @Transactional
    public TrialVo create(TrialCreateRequest request) {
        LoginUser current = scopeService.current();
        long tenantId = scopeService.tenantId();
        MixRecipe recipe = recipeRepository.findByIdAndTenantId(request.recipeId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方不存在"));
        scopeService.assertSiteAccess(current, recipe.getSiteId());
        MixRecipeVersion version = versionRepository.findByIdAndTenantId(request.versionId(), tenantId)
                .orElseThrow(() -> BizException.notFound("配方版本不存在"));
        if (!Objects.equals(version.getRecipeId(), recipe.getId())) {
            throw BizException.badRequest("配方版本不属于所选配方");
        }
        TrialMix trial = new TrialMix();
        trial.setTenantId(tenantId);
        trial.setSiteId(recipe.getSiteId());
        trial.setTrialNo(generateTrialNo(tenantId));
        trial.setRecipeId(recipe.getId());
        trial.setVersionId(version.getId());
        trial.setTrialDate(request.trialDate());
        trial.setMaterialBatches(trimToNull(request.materialBatches()));
        trial.setConclusion(M3Constants.CONCLUSION_PENDING);
        trial.setRemark(trimToNull(request.remark()));
        trial.setCreatedBy(current.getId());
        trial.setUpdatedBy(current.getId());
        trialRepository.save(trial);
        return toVoList(List.of(trial)).get(0);
    }

    @Transactional
    public TrialVo recordConclusion(Long id, TrialConclusionRequest request) {
        LoginUser current = scopeService.current();
        // 悲观写锁：试配结论录入串行化，避免并发重复提交或覆盖
        TrialMix trial = trialRepository.findByIdAndTenantIdForUpdate(id, scopeService.tenantId())
                .orElseThrow(() -> BizException.notFound("试配记录不存在"));
        scopeService.assertSiteAccess(current, trial.getSiteId());
        if (!M3Constants.CONCLUSION_PENDING.equals(trial.getConclusion())) {
            throw BizException.badRequest("试配结论已录入，不可重复提交");
        }
        String conclusion = request.conclusion() == null ? "" : request.conclusion().trim().toUpperCase();
        if (!M3Constants.CONCLUSION_PASS.equals(conclusion) && !M3Constants.CONCLUSION_FAIL.equals(conclusion)) {
            throw BizException.badRequest("试配结论仅支持 PASS（通过）/ FAIL（不通过）");
        }
        trial.setSlump(trimToNull(request.slump()));
        // 与库表 NUMERIC(10,2) 精度对齐
        trial.setStrength7d(request.strength7d() == null ? null
                : request.strength7d().setScale(2, RoundingMode.HALF_UP));
        trial.setStrength28d(request.strength28d() == null ? null
                : request.strength28d().setScale(2, RoundingMode.HALF_UP));
        trial.setConclusion(conclusion);
        if (request.remark() != null) {
            trial.setRemark(trimToNull(request.remark()));
        }
        trial.setUpdatedBy(current.getId());
        trialRepository.save(trial);
        return toVoList(List.of(trial)).get(0);
    }

    private List<TrialVo> toVoList(List<TrialMix> trials) {
        if (trials.isEmpty()) {
            return List.of();
        }
        List<Long> recipeIds = trials.stream().map(TrialMix::getRecipeId).filter(Objects::nonNull).distinct().toList();
        Map<Long, MixRecipe> recipeMap = recipeRepository.findAllById(recipeIds).stream()
                .collect(Collectors.toMap(MixRecipe::getId, Function.identity()));
        List<Long> versionIds = trials.stream().map(TrialMix::getVersionId).filter(Objects::nonNull).distinct().toList();
        Map<Long, MixRecipeVersion> versionMap = versionRepository.findAllById(versionIds).stream()
                .collect(Collectors.toMap(MixRecipeVersion::getId, Function.identity()));
        return trials.stream().map(t -> {
            MixRecipe recipe = recipeMap.get(t.getRecipeId());
            MixRecipeVersion version = versionMap.get(t.getVersionId());
            return new TrialVo(t.getId(), t.getSiteId(), t.getTrialNo(), t.getRecipeId(),
                    recipe == null ? null : recipe.getCode(), recipe == null ? null : recipe.getName(),
                    t.getVersionId(), version == null ? null : version.getVersionNo(),
                    recipe == null ? null : recipe.getStrengthGrade(), t.getTrialDate(),
                    t.getMaterialBatches(), t.getSlump(), t.getStrength7d(), t.getStrength28d(),
                    t.getConclusion(), t.getRemark(), t.getCreatedAt(), t.getUpdatedAt());
        }).toList();
    }

    private String generateTrialNo(long tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "TM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
            if (!trialRepository.existsByTenantIdAndTrialNo(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("生成试配编号失败，请重试");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
