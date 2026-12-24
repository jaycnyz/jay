package com.concrete.platform.modules.m4.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushResultVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BackflushTaskOption;
import com.concrete.platform.modules.m4.dto.InventoryDtos.BatchStockVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.IssueCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.IssueVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.LedgerVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.LossCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.ReturnCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.ReturnVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StockSummaryVo;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StocktakeCreateRequest;
import com.concrete.platform.modules.m4.dto.InventoryDtos.StocktakeVo;
import com.concrete.platform.modules.m4.service.StockService;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/m4")
public class InventoryController {

    private final StockService stockService;

    public InventoryController(StockService stockService) {
        this.stockService = stockService;
    }

    @GetMapping("/inventory/summary")
    @PreAuthorize("hasAnyAuthority('m4:inventory:list','m4:stocktake:list','m4:return:list')")
    public ApiResponse<List<StockSummaryVo>> summary(@RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) Long siteId) {
        return ApiResponse.ok(stockService.stockSummary(keyword, siteId));
    }

    @GetMapping("/inventory/batches")
    @PreAuthorize("hasAnyAuthority('m4:inventory:list','m4:stocktake:list','m4:return:list')")
    public ApiResponse<List<BatchStockVo>> batchStock(@RequestParam Long materialId) {
        return ApiResponse.ok(stockService.batchStock(materialId));
    }

    @GetMapping("/inventory/ledger")
    @PreAuthorize("hasAuthority('m4:inventory:list')")
    public ApiResponse<PageResult<LedgerVo>> ledger(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        return ApiResponse.ok(stockService.ledgerPage(page, size, materialId, batchId, bizType, startTime, endTime));
    }

    @GetMapping("/inventory/issues")
    @PreAuthorize("hasAnyAuthority('m4:inventory:list','m4:inventory:issue','m4:inventory:backflush')")
    public ApiResponse<PageResult<IssueVo>> issues(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String issueType,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long taskId) {
        return ApiResponse.ok(stockService.issuePage(page, size, issueType, materialId, taskId));
    }

    @PostMapping("/inventory/issues")
    @PreAuthorize("hasAuthority('m4:inventory:issue')")
    @Audit(module = "库存管理", action = "生产领用")
    public ApiResponse<IssueVo> issue(@Valid @RequestBody IssueCreateRequest request) {
        return ApiResponse.ok(stockService.manualIssue(request));
    }

    @GetMapping("/inventory/backflush-tasks")
    @PreAuthorize("hasAuthority('m4:inventory:backflush')")
    public ApiResponse<List<BackflushTaskOption>> backflushTasks() {
        return ApiResponse.ok(stockService.backflushTasks());
    }

    @PostMapping("/inventory/backflush")
    @PreAuthorize("hasAuthority('m4:inventory:backflush')")
    @Audit(module = "库存管理", action = "任务倒冲")
    public ApiResponse<BackflushResultVo> backflush(@Valid @RequestBody BackflushRequest request) {
        return ApiResponse.ok(stockService.backflush(request));
    }

    @PostMapping("/inventory/loss")
    @PreAuthorize("hasAuthority('m4:inventory:loss')")
    @Audit(module = "库存管理", action = "损耗登记")
    public ApiResponse<Void> loss(@Valid @RequestBody LossCreateRequest request) {
        stockService.recordLoss(request);
        return ApiResponse.ok();
    }

    @GetMapping("/stocktakes")
    @PreAuthorize("hasAuthority('m4:stocktake:list')")
    public ApiResponse<PageResult<StocktakeVo>> stocktakes(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(stockService.stocktakePage(page, size, materialId, batchId, startDate, endDate));
    }

    @PostMapping("/stocktakes")
    @PreAuthorize("hasAuthority('m4:stocktake:create')")
    @Audit(module = "库存盘点", action = "盘点")
    public ApiResponse<StocktakeVo> stocktake(@Valid @RequestBody StocktakeCreateRequest request) {
        return ApiResponse.ok(stockService.stocktake(request));
    }

    @GetMapping("/returns")
    @PreAuthorize("hasAuthority('m4:return:list')")
    public ApiResponse<PageResult<ReturnVo>> returns(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endTime) {
        return ApiResponse.ok(stockService.returnPage(page, size, materialId, supplierId, startTime, endTime));
    }

    @PostMapping("/returns")
    @PreAuthorize("hasAuthority('m4:return:create')")
    @Audit(module = "退货管理", action = "退货")
    public ApiResponse<ReturnVo> returnBatch(@Valid @RequestBody ReturnCreateRequest request) {
        return ApiResponse.ok(stockService.returnBatch(request));
    }
}
