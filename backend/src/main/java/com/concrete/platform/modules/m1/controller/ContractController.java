package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractDetailVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractSaveRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractUpdateRequest;
import com.concrete.platform.modules.m1.dto.ContractDtos.ContractVo;
import com.concrete.platform.modules.m1.dto.ContractDtos.PriceAdjustmentRequest;
import com.concrete.platform.modules.m1.service.ContractService;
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
@RequestMapping("/api/m1/contracts")
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:contract:list')")
    public ApiResponse<PageResult<ContractVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(contractService.page(page, size, keyword, customerId, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:contract:list')")
    public ApiResponse<ContractDetailVo> detail(@PathVariable Long id) {
        return ApiResponse.ok(contractService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m1:contract:create')")
    @Audit(module = "合同与价格", action = "新增合同")
    public ApiResponse<ContractDetailVo> create(@Valid @RequestBody ContractSaveRequest request) {
        return ApiResponse.ok(contractService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:contract:update')")
    @Audit(module = "合同与价格", action = "编辑合同")
    public ApiResponse<ContractDetailVo> update(@PathVariable Long id,
                                                @Valid @RequestBody ContractUpdateRequest request) {
        return ApiResponse.ok(contractService.update(id, request));
    }

    @PostMapping("/{id}/price-adjustments")
    @PreAuthorize("hasAuthority('m1:contract:price')")
    @Audit(module = "合同与价格", action = "调价")
    public ApiResponse<ContractDetailVo> priceAdjust(@PathVariable Long id,
                                                     @Valid @RequestBody PriceAdjustmentRequest request) {
        return ApiResponse.ok(contractService.priceAdjust(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('m1:contract:status')")
    @Audit(module = "合同与价格", action = "合同生效")
    public ApiResponse<ContractDetailVo> activate(@PathVariable Long id) {
        return ApiResponse.ok(contractService.activate(id));
    }

    @PostMapping("/{id}/invalidate")
    @PreAuthorize("hasAuthority('m1:contract:status')")
    @Audit(module = "合同与价格", action = "合同失效")
    public ApiResponse<ContractDetailVo> invalidate(@PathVariable Long id) {
        return ApiResponse.ok(contractService.invalidate(id));
    }
}
