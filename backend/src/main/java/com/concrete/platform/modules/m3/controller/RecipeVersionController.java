package com.concrete.platform.modules.m3.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeDetailVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionOption;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionUpdateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.ReviewRequest;
import com.concrete.platform.modules.m3.service.RecipeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/m3/recipe-versions")
public class RecipeVersionController {

    private final RecipeService recipeService;

    public RecipeVersionController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping("/options")
    public ApiResponse<java.util.List<RecipeVersionOption>> options() {
        return ApiResponse.ok(recipeService.versionOptions());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m3:recipe:update')")
    @Audit(module = "配方管理", action = "编辑配方版本")
    public ApiResponse<RecipeDetailVo> update(@PathVariable Long id,
                                              @Valid @RequestBody RecipeVersionUpdateRequest request) {
        return ApiResponse.ok(recipeService.updateVersion(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('m3:recipe:submit')")
    @Audit(module = "配方管理", action = "提交配方审核")
    public ApiResponse<RecipeDetailVo> submit(@PathVariable Long id) {
        return ApiResponse.ok(recipeService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('m3:recipe:approve')")
    @Audit(module = "配方管理", action = "配方版本生效")
    public ApiResponse<RecipeDetailVo> approve(@PathVariable Long id,
                                               @RequestBody(required = false) ReviewRequest request) {
        return ApiResponse.ok(recipeService.approve(id, request));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('m3:recipe:approve')")
    @Audit(module = "配方管理", action = "配方版本驳回")
    public ApiResponse<RecipeDetailVo> reject(@PathVariable Long id,
                                              @RequestBody(required = false) ReviewRequest request) {
        return ApiResponse.ok(recipeService.reject(id, request));
    }

    @PostMapping("/{id}/expire")
    @PreAuthorize("hasAuthority('m3:recipe:expire')")
    @Audit(module = "配方管理", action = "配方版本失效")
    public ApiResponse<RecipeDetailVo> expire(@PathVariable Long id) {
        return ApiResponse.ok(recipeService.expire(id));
    }
}
