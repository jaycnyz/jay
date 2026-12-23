package com.concrete.platform.modules.m3.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.modules.m3.dto.ConversionDtos.ConversionRequest;
import com.concrete.platform.modules.m3.dto.ConversionDtos.ConversionVo;
import com.concrete.platform.modules.m3.dto.ConversionDtos.CostVo;
import com.concrete.platform.modules.m3.service.ConversionService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/m3/conversion")
public class ConversionController {

    private final ConversionService conversionService;

    public ConversionController(ConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @PostMapping("/{versionId}")
    @PreAuthorize("hasAuthority('m3:conversion:list')")
    public ApiResponse<ConversionVo> convert(@PathVariable Long versionId,
                                             @Valid @RequestBody ConversionRequest request) {
        return ApiResponse.ok(conversionService.convert(versionId, request));
    }

    @GetMapping("/{versionId}/cost")
    @PreAuthorize("hasAuthority('m3:conversion:list')")
    public ApiResponse<CostVo> cost(@PathVariable Long versionId) {
        return ApiResponse.ok(conversionService.cost(versionId));
    }
}
