package com.concrete.platform.modules.m3.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialConclusionRequest;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialCreateRequest;
import com.concrete.platform.modules.m3.dto.TrialDtos.TrialVo;
import com.concrete.platform.modules.m3.service.TrialService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/m3/trials")
public class TrialController {

    private final TrialService trialService;

    public TrialController(TrialService trialService) {
        this.trialService = trialService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('m3:trial:list')")
    public ApiResponse<PageResult<TrialVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long recipeId,
            @RequestParam(required = false) String conclusion,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(trialService.page(page, size, keyword, recipeId, conclusion, startDate, endDate));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('m3:trial:create')")
    @Audit(module = "试配管理", action = "新增试配申请")
    public ApiResponse<TrialVo> create(@Valid @RequestBody TrialCreateRequest request) {
        return ApiResponse.ok(trialService.create(request));
    }

    @PostMapping("/{id}/conclusion")
    @PreAuthorize("hasAuthority('m3:trial:conclusion')")
    @Audit(module = "试配管理", action = "试配结论")
    public ApiResponse<TrialVo> conclusion(@PathVariable Long id,
                                           @Valid @RequestBody TrialConclusionRequest request) {
        return ApiResponse.ok(trialService.recordConclusion(id, request));
    }
}
