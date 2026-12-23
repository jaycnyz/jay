package com.concrete.platform.modules.m3.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeCreateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeDetailVo;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeOption;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeUpdateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVersionCreateRequest;
import com.concrete.platform.modules.m3.dto.RecipeDtos.RecipeVo;
import com.concrete.platform.modules.m3.service.RecipeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/m3/recipes")
public class RecipeController {

    private final RecipeService recipeService;

    public RecipeController(RecipeService recipeService) {
        this.recipeService = recipeService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m3:recipe:list')")
    public ApiResponse<PageResult<RecipeVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String strengthGrade,
            @RequestParam(required = false) String slump,
            @RequestParam(required = false) String impermeabilityGrade,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(recipeService.page(page, size, keyword, strengthGrade, slump,
                impermeabilityGrade, status));
    }

    @GetMapping("/options")
    public ApiResponse<List<RecipeOption>> options() {
        return ApiResponse.ok(recipeService.options());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('m3:recipe:list')")
    public ApiResponse<RecipeDetailVo> detail(@PathVariable Long id) {
        return ApiResponse.ok(recipeService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m3:recipe:create')")
    @Audit(module = "配方管理", action = "新增配方")
    public ApiResponse<RecipeDetailVo> create(@Valid @RequestBody RecipeCreateRequest request) {
        return ApiResponse.ok(recipeService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m3:recipe:update')")
    @Audit(module = "配方管理", action = "编辑配方")
    public ApiResponse<RecipeDetailVo> update(@PathVariable Long id,
                                              @Valid @RequestBody RecipeUpdateRequest request) {
        return ApiResponse.ok(recipeService.updateRecipe(id, request));
    }

    @PostMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('m3:recipe:create')")
    @Audit(module = "配方管理", action = "新增配方版本")
    public ApiResponse<RecipeDetailVo> createVersion(@PathVariable Long id,
                                                     @Valid @RequestBody RecipeVersionCreateRequest request) {
        return ApiResponse.ok(recipeService.createVersion(id, request));
    }
}
