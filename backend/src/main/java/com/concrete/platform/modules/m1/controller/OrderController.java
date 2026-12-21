package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderChangeLogVo;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderChangeRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderSaveRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderVoidRequest;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderVo;
import com.concrete.platform.modules.m1.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/m1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:order:list')")
    public ApiResponse<PageResult<OrderVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long constructionSiteId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        return ApiResponse.ok(orderService.page(page, size, keyword, customerId, constructionSiteId,
                status, startTime, endTime));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:order:list')")
    public ApiResponse<OrderVo> get(@PathVariable Long id) {
        return ApiResponse.ok(orderService.get(id));
    }

    @GetMapping("/{id}/changes")
    @PreAuthorize("hasAuthority('m1:order:list')")
    public ApiResponse<List<OrderChangeLogVo>> changes(@PathVariable Long id) {
        return ApiResponse.ok(orderService.changes(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m1:order:create')")
    @Audit(module = "要货订单", action = "新增订单")
    public ApiResponse<OrderVo> create(@Valid @RequestBody OrderSaveRequest request) {
        return ApiResponse.ok(orderService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m1:order:change')")
    @Audit(module = "要货订单", action = "编辑订单")
    public ApiResponse<OrderVo> update(@PathVariable Long id, @Valid @RequestBody OrderSaveRequest request) {
        return ApiResponse.ok(orderService.update(id, request));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('m1:order:status')")
    @Audit(module = "要货订单", action = "确认订单")
    public ApiResponse<OrderVo> confirm(@PathVariable Long id) {
        return ApiResponse.ok(orderService.confirm(id));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('m1:order:status')")
    @Audit(module = "要货订单", action = "开始执行订单")
    public ApiResponse<OrderVo> start(@PathVariable Long id) {
        return ApiResponse.ok(orderService.start(id));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('m1:order:status')")
    @Audit(module = "要货订单", action = "完成订单")
    public ApiResponse<OrderVo> complete(@PathVariable Long id) {
        return ApiResponse.ok(orderService.complete(id));
    }

    @PostMapping("/{id}/changes")
    @PreAuthorize("hasAuthority('m1:order:change')")
    @Audit(module = "要货订单", action = "订单变更")
    public ApiResponse<OrderVo> change(@PathVariable Long id, @Valid @RequestBody OrderChangeRequest request) {
        return ApiResponse.ok(orderService.change(id, request));
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("hasAuthority('m1:order:change')")
    @Audit(module = "要货订单", action = "作废订单")
    public ApiResponse<OrderVo> voidOrder(@PathVariable Long id,
                                          @RequestBody(required = false) OrderVoidRequest request) {
        return ApiResponse.ok(orderService.voidOrder(id, request));
    }
}
