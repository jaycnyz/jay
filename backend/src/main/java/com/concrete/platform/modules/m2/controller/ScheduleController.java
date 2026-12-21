package com.concrete.platform.modules.m2.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m2.dto.TaskDtos.CapacityRowVo;
import com.concrete.platform.modules.m2.dto.TaskDtos.ConflictVo;
import com.concrete.platform.modules.m2.dto.TaskDtos.ScheduleDraftRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.ScheduleDraftResult;
import com.concrete.platform.modules.m2.service.ScheduleService;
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
import java.util.List;

@RestController
@RequestMapping("/api/m2/schedule")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/capacity")
    @PreAuthorize("hasAuthority('m2:schedule:list')")
    public ApiResponse<List<CapacityRowVo>> capacity(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long lineId) {
        return ApiResponse.ok(scheduleService.capacity(startDate, endDate, lineId));
    }

    @GetMapping("/conflicts")
    @PreAuthorize("hasAuthority('m2:schedule:list')")
    public ApiResponse<List<ConflictVo>> conflicts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(scheduleService.conflicts(startDate, endDate));
    }

    @PostMapping("/drafts")
    @PreAuthorize("hasAuthority('m2:schedule:generate')")
    @Audit(module = "生产排产", action = "从订单生成排产草稿")
    public ApiResponse<ScheduleDraftResult> drafts(@Valid @RequestBody ScheduleDraftRequest request) {
        return ApiResponse.ok(scheduleService.generateDrafts(request));
    }
}
