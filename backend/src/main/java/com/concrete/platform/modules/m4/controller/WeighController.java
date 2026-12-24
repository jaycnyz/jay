package com.concrete.platform.modules.m4.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m4.dto.WeighDtos.BatchVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionCreateRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionItemSaveRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionItemVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.InspectionVo;
import com.concrete.platform.modules.m4.dto.WeighDtos.WeighCreateRequest;
import com.concrete.platform.modules.m4.dto.WeighDtos.WeighVo;
import com.concrete.platform.modules.m4.service.WeighService;
import com.concrete.platform.modules.m4.weighbridge.WeighbridgeReader;
import com.concrete.platform.modules.m4.weighbridge.WeighbridgeService;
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
@RequestMapping("/api/m4")
public class WeighController {

    private final WeighService weighService;
    private final WeighbridgeService weighbridgeService;

    public WeighController(WeighService weighService, WeighbridgeService weighbridgeService) {
        this.weighService = weighService;
        this.weighbridgeService = weighbridgeService;
    }

    @GetMapping("/weighbills")
    @PreAuthorize("hasAuthority('m4:weigh:list')")
    public ApiResponse<PageResult<WeighVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        return ApiResponse.ok(weighService.weighPage(page, size, keyword, status, materialId, supplierId,
                startTime, endTime));
    }

    @PostMapping("/weighbills")
    @PreAuthorize("hasAuthority('m4:weigh:create')")
    @Audit(module = "地磅过磅", action = "手工过磅")
    public ApiResponse<WeighVo> create(@Valid @RequestBody WeighCreateRequest request) {
        return ApiResponse.ok(weighService.createWeigh(request));
    }

    @GetMapping("/weighbills/adapters")
    @PreAuthorize("hasAuthority('m4:weigh:list')")
    public ApiResponse<List<WeighbridgeService.AdapterInfo>> adapters() {
        return ApiResponse.ok(weighbridgeService.adapters());
    }

    @PostMapping("/weighbills/read")
    @PreAuthorize("hasAuthority('m4:weigh:list')")
    public ApiResponse<WeighbridgeReader.Reading> read(@RequestParam String source,
                                                       @RequestBody(required = false) WeighbridgeReader.ReadRequest request) {
        return ApiResponse.ok(weighbridgeService.read(source, request));
    }

    @GetMapping("/inspection-items")
    @PreAuthorize("hasAnyAuthority('m4:weigh:list','m4:inspection:config','m4:inspection:create')")
    public ApiResponse<List<InspectionItemVo>> inspectionItems(@RequestParam(required = false) String status) {
        return ApiResponse.ok(weighService.inspectionItems(status));
    }

    @PostMapping("/inspection-items")
    @PreAuthorize("hasAuthority('m4:inspection:config')")
    @Audit(module = "进厂检验", action = "新增快检项目")
    public ApiResponse<InspectionItemVo> createItem(@Valid @RequestBody InspectionItemSaveRequest request) {
        return ApiResponse.ok(weighService.createInspectionItem(request));
    }

    @PutMapping("/inspection-items/{id}")
    @PreAuthorize("hasAuthority('m4:inspection:config')")
    @Audit(module = "进厂检验", action = "编辑快检项目")
    public ApiResponse<InspectionItemVo> updateItem(@PathVariable Long id,
                                                    @Valid @RequestBody InspectionItemSaveRequest request) {
        return ApiResponse.ok(weighService.updateInspectionItem(id, request));
    }

    @PostMapping("/inspections")
    @PreAuthorize("hasAuthority('m4:inspection:create')")
    @Audit(module = "进厂检验", action = "进厂检验")
    public ApiResponse<InspectionVo> inspect(@Valid @RequestBody InspectionCreateRequest request) {
        return ApiResponse.ok(weighService.createInspection(request));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAnyAuthority('m4:weigh:list','m4:return:list','m4:inventory:list','m4:stocktake:list')")
    public ApiResponse<PageResult<BatchVo>> batches(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(weighService.batchPage(page, size, keyword, materialId, supplierId, status));
    }

    @PostMapping("/batches/{id}/inbound")
    @PreAuthorize("hasAuthority('m4:batch:inbound')")
    @Audit(module = "入库管理", action = "批次入库")
    public ApiResponse<BatchVo> inbound(@PathVariable Long id) {
        return ApiResponse.ok(weighService.inbound(id));
    }
}
