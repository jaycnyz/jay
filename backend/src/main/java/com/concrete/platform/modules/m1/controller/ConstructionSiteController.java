package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteOption;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteSaveRequest;
import com.concrete.platform.modules.m1.dto.CustomerDtos.ConstructionSiteVo;
import com.concrete.platform.modules.m1.service.ConstructionSiteService;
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
@RequestMapping("/api/m1/construction-sites")
public class ConstructionSiteController {

    private final ConstructionSiteService constructionSiteService;

    public ConstructionSiteController(ConstructionSiteService constructionSiteService) {
        this.constructionSiteService = constructionSiteService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:customer:list')")
    public ApiResponse<PageResult<ConstructionSiteVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(constructionSiteService.page(page, size, keyword, customerId, status));
    }

    @GetMapping("/options")
    public ApiResponse<List<ConstructionSiteOption>> options(@RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(constructionSiteService.options(customerId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m1:site:create')")
    @Audit(module = "客户与工地", action = "新增工地")
    public ApiResponse<ConstructionSiteVo> create(@Valid @RequestBody ConstructionSiteSaveRequest request) {
        return ApiResponse.ok(constructionSiteService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:site:update')")
    @Audit(module = "客户与工地", action = "编辑工地")
    public ApiResponse<ConstructionSiteVo> update(@PathVariable Long id,
                                                  @Valid @RequestBody ConstructionSiteSaveRequest request) {
        return ApiResponse.ok(constructionSiteService.update(id, request));
    }
}
