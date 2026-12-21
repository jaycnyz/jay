package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m1.dto.PaymentDtos.PaymentSaveRequest;
import com.concrete.platform.modules.m1.dto.PaymentDtos.PaymentVo;
import com.concrete.platform.modules.m1.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/m1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:payment:list')")
    public ApiResponse<PageResult<PaymentVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long contractId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(paymentService.page(page, size, customerId, contractId, startDate, endDate));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m1:payment:create')")
    @Audit(module = "回款登记", action = "新增回款")
    public ApiResponse<PaymentVo> create(@Valid @RequestBody PaymentSaveRequest request) {
        return ApiResponse.ok(paymentService.create(request));
    }
}
