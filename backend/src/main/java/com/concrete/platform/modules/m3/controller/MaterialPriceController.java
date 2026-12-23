package com.concrete.platform.modules.m3.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m3.dto.MaterialPriceDtos.PriceSaveRequest;
import com.concrete.platform.modules.m3.dto.MaterialPriceDtos.PriceVo;
import com.concrete.platform.modules.m3.service.MaterialPriceService;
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

@RestController
@RequestMapping("/api/m3/material-prices")
public class MaterialPriceController {

    private final MaterialPriceService materialPriceService;

    public MaterialPriceController(MaterialPriceService materialPriceService) {
        this.materialPriceService = materialPriceService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m3:price:list')")
    public ApiResponse<PageResult<PriceVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(materialPriceService.page(page, size, keyword, status));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m3:price:create')")
    @Audit(module = "材料单价", action = "新增材料单价")
    public ApiResponse<PriceVo> create(@Valid @RequestBody PriceSaveRequest request) {
        return ApiResponse.ok(materialPriceService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m3:price:update')")
    @Audit(module = "材料单价", action = "调整材料单价")
    public ApiResponse<PriceVo> update(@PathVariable Long id, @Valid @RequestBody PriceSaveRequest request) {
        return ApiResponse.ok(materialPriceService.update(id, request));
    }
}
