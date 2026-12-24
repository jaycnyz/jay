package com.concrete.platform.modules.m4.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.AppointmentCreateRequest;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.AppointmentVo;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.PurchaseSaveRequest;
import com.concrete.platform.modules.m4.dto.PurchaseDtos.PurchaseVo;
import com.concrete.platform.modules.m4.service.PurchaseService;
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
@RequestMapping("/api/m4")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping("/purchase-orders")
    @PreAuthorize("hasAuthority('m4:purchase:list')")
    public ApiResponse<PageResult<PurchaseVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long materialId) {
        return ApiResponse.ok(purchaseService.page(page, size, keyword, status, supplierId, materialId));
    }

    @PostMapping("/purchase-orders")
    @PreAuthorize("hasAuthority('m4:purchase:create')")
    @Audit(module = "采购管理", action = "新增采购订单")
    public ApiResponse<PurchaseVo> create(@Valid @RequestBody PurchaseSaveRequest request) {
        return ApiResponse.ok(purchaseService.create(request));
    }

    @PutMapping("/purchase-orders/{id}")
    @PreAuthorize("hasAuthority('m4:purchase:update')")
    @Audit(module = "采购管理", action = "编辑采购订单")
    public ApiResponse<PurchaseVo> update(@PathVariable Long id,
                                          @Valid @RequestBody PurchaseSaveRequest request) {
        return ApiResponse.ok(purchaseService.update(id, request));
    }

    @PostMapping("/purchase-orders/{id}/confirm")
    @PreAuthorize("hasAuthority('m4:purchase:status')")
    @Audit(module = "采购管理", action = "采购订单确认下单")
    public ApiResponse<PurchaseVo> confirm(@PathVariable Long id) {
        return ApiResponse.ok(purchaseService.confirm(id));
    }

    @PostMapping("/purchase-orders/{id}/complete")
    @PreAuthorize("hasAuthority('m4:purchase:status')")
    @Audit(module = "采购管理", action = "采购订单完成")
    public ApiResponse<PurchaseVo> complete(@PathVariable Long id) {
        return ApiResponse.ok(purchaseService.complete(id));
    }

    @PostMapping("/purchase-orders/{id}/cancel")
    @PreAuthorize("hasAuthority('m4:purchase:status')")
    @Audit(module = "采购管理", action = "采购订单取消")
    public ApiResponse<PurchaseVo> cancel(@PathVariable Long id) {
        return ApiResponse.ok(purchaseService.cancel(id));
    }

    @GetMapping("/arrival-appointments")
    @PreAuthorize("hasAuthority('m4:purchase:list')")
    public ApiResponse<PageResult<AppointmentVo>> appointments(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long purchaseOrderId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(purchaseService.appointmentPage(page, size, purchaseOrderId, status));
    }

    @PostMapping("/arrival-appointments")
    @PreAuthorize("hasAuthority('m4:appointment:create')")
    @Audit(module = "采购管理", action = "到货预约")
    public ApiResponse<AppointmentVo> createAppointment(@Valid @RequestBody AppointmentCreateRequest request) {
        return ApiResponse.ok(purchaseService.createAppointment(request));
    }

    @PostMapping("/arrival-appointments/{id}/cancel")
    @PreAuthorize("hasAuthority('m4:appointment:create')")
    @Audit(module = "采购管理", action = "取消到货预约")
    public ApiResponse<AppointmentVo> cancelAppointment(@PathVariable Long id) {
        return ApiResponse.ok(purchaseService.cancelAppointment(id));
    }
}
