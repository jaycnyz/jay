package com.concrete.platform.modules.m2.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m2.dto.LineDtos.LineOption;
import com.concrete.platform.modules.m2.dto.LineDtos.LineSaveRequest;
import com.concrete.platform.modules.m2.dto.LineDtos.LineVo;
import com.concrete.platform.modules.m2.service.ProductionLineService;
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
@RequestMapping("/api/m2/lines")
public class ProductionLineController {

    private final ProductionLineService lineService;

    public ProductionLineController(ProductionLineService lineService) {
        this.lineService = lineService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m2:line:list')")
    public ApiResponse<PageResult<LineVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(lineService.page(page, size, keyword, status));
    }

    @GetMapping("/options")
    public ApiResponse<List<LineOption>> options() {
        return ApiResponse.ok(lineService.options());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m2:line:create')")
    @Audit(module = "产线产能", action = "新增产线")
    public ApiResponse<LineVo> create(@Valid @RequestBody LineSaveRequest request) {
        return ApiResponse.ok(lineService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m2:line:update')")
    @Audit(module = "产线产能", action = "编辑产线")
    public ApiResponse<LineVo> update(@PathVariable Long id, @Valid @RequestBody LineSaveRequest request) {
        return ApiResponse.ok(lineService.update(id, request));
    }
}
