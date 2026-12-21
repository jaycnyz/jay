package com.concrete.platform.modules.m2.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskCancelRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskCreateRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskUpdateRequest;
import com.concrete.platform.modules.m2.dto.TaskDtos.TaskVo;
import com.concrete.platform.modules.m2.service.TaskService;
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

import java.time.LocalDate;

@RestController
@RequestMapping("/api/m2/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m2:task:list')")
    public ApiResponse<PageResult<TaskVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long lineId,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(taskService.page(page, size, keyword, status, lineId, orderId, startDate, endDate));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('m2:task:list')")
    public ApiResponse<TaskVo> get(@PathVariable Long id) {
        return ApiResponse.ok(taskService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m2:task:create')")
    @Audit(module = "生产任务", action = "新增任务单")
    public ApiResponse<TaskVo> create(@Valid @RequestBody TaskCreateRequest request) {
        return ApiResponse.ok(taskService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('m2:task:adjust')")
    @Audit(module = "生产排产", action = "排产调整")
    public ApiResponse<TaskVo> update(@PathVariable Long id, @Valid @RequestBody TaskUpdateRequest request) {
        return ApiResponse.ok(taskService.update(id, request));
    }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize("hasAuthority('m2:task:status')")
    @Audit(module = "生产任务", action = "下发任务单")
    public ApiResponse<TaskVo> dispatch(@PathVariable Long id) {
        return ApiResponse.ok(taskService.dispatch(id));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('m2:task:status')")
    @Audit(module = "生产任务", action = "开始生产")
    public ApiResponse<TaskVo> start(@PathVariable Long id) {
        return ApiResponse.ok(taskService.start(id));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('m2:task:status')")
    @Audit(module = "生产任务", action = "完成任务单")
    public ApiResponse<TaskVo> complete(@PathVariable Long id) {
        return ApiResponse.ok(taskService.complete(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('m2:task:adjust')")
    @Audit(module = "生产任务", action = "取消任务单")
    public ApiResponse<TaskVo> cancel(@PathVariable Long id,
                                      @RequestBody(required = false) TaskCancelRequest request) {
        return ApiResponse.ok(taskService.cancel(id, request));
    }
}
