package com.concrete.platform.modules.m2.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m2.dto.HandoverDtos.HandoverSaveRequest;
import com.concrete.platform.modules.m2.dto.HandoverDtos.HandoverVo;
import com.concrete.platform.modules.m2.service.HandoverService;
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
@RequestMapping("/api/m2/shift-handovers")
public class ShiftHandoverController {

    private final HandoverService handoverService;

    public ShiftHandoverController(HandoverService handoverService) {
        this.handoverService = handoverService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m2:handover:list')")
    public ApiResponse<PageResult<HandoverVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long lineId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(handoverService.page(page, size, lineId, startDate, endDate));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m2:handover:create')")
    @Audit(module = "交接班", action = "提交交接班")
    public ApiResponse<HandoverVo> create(@Valid @RequestBody HandoverSaveRequest request) {
        return ApiResponse.ok(handoverService.create(request));
    }
}
