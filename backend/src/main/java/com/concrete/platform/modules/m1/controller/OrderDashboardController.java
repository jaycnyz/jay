package com.concrete.platform.modules.m1.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.modules.m1.dto.OrderDtos.OrderDashboardVo;
import com.concrete.platform.modules.m1.service.OrderService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/m1/order-dashboard")
public class OrderDashboardController {

    private final OrderService orderService;

    public OrderDashboardController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m1:dashboard:view')")
    public ApiResponse<OrderDashboardVo> dashboard(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        return ApiResponse.ok(orderService.dashboard(startTime, endTime));
    }
}
