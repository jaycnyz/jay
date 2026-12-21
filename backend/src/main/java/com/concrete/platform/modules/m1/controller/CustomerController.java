package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerOption;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerSaveRequest;
import com.concrete.platform.modules.m1.dto.CustomerDtos.CustomerVo;
import com.concrete.platform.modules.m1.service.CustomerService;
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
@RequestMapping("/api/m1/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:customer:list')")
    public ApiResponse<PageResult<CustomerVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(customerService.page(page, size, keyword, status));
    }

    @GetMapping("/options")
    public ApiResponse<List<CustomerOption>> options() {
        return ApiResponse.ok(customerService.options());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m1:customer:create')")
    @Audit(module = "客户与工地", action = "新增客户")
    public ApiResponse<CustomerVo> create(@Valid @RequestBody CustomerSaveRequest request) {
        return ApiResponse.ok(customerService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:customer:update')")
    @Audit(module = "客户与工地", action = "编辑客户")
    public ApiResponse<CustomerVo> update(@PathVariable Long id, @Valid @RequestBody CustomerSaveRequest request) {
        return ApiResponse.ok(customerService.update(id, request));
    }
}
