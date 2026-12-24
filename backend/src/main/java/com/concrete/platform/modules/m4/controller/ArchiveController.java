package com.concrete.platform.modules.m4.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialOption;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialSaveRequest;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.MaterialVo;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierOption;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierSaveRequest;
import com.concrete.platform.modules.m4.dto.ArchiveDtos.SupplierVo;
import com.concrete.platform.modules.m4.service.ArchiveService;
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

import java.util.List;

@RestController
@RequestMapping("/api/m4")
public class ArchiveController {

    private final ArchiveService archiveService;

    public ArchiveController(ArchiveService archiveService) {
        this.archiveService = archiveService;
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('m4:material:list')")
    public ApiResponse<PageResult<SupplierVo>> supplierPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(archiveService.supplierPage(page, size, keyword, status));
    }

    @GetMapping("/suppliers/options")
    public ApiResponse<List<SupplierOption>> supplierOptions() {
        return ApiResponse.ok(archiveService.supplierOptions());
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAuthority('m4:supplier:create')")
    @Audit(module = "供应商与材料", action = "新增供应商")
    public ApiResponse<SupplierVo> createSupplier(@Valid @RequestBody SupplierSaveRequest request) {
        return ApiResponse.ok(archiveService.createSupplier(request));
    }

    @PutMapping("/suppliers/{id}")
    @PreAuthorize("hasAuthority('m4:supplier:update')")
    @Audit(module = "供应商与材料", action = "编辑供应商")
    public ApiResponse<SupplierVo> updateSupplier(@PathVariable Long id,
                                                  @Valid @RequestBody SupplierSaveRequest request) {
        return ApiResponse.ok(archiveService.updateSupplier(id, request));
    }

    @GetMapping("/materials")
    @PreAuthorize("hasAuthority('m4:material:list')")
    public ApiResponse<PageResult<MaterialVo>> materialPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String materialType,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(archiveService.materialPage(page, size, keyword, materialType, status));
    }

    @GetMapping("/materials/options")
    public ApiResponse<List<MaterialOption>> materialOptions() {
        return ApiResponse.ok(archiveService.materialOptions());
    }

    @PostMapping("/materials")
    @PreAuthorize("hasAuthority('m4:material:create')")
    @Audit(module = "供应商与材料", action = "新增材料档案")
    public ApiResponse<MaterialVo> createMaterial(@Valid @RequestBody MaterialSaveRequest request) {
        return ApiResponse.ok(archiveService.createMaterial(request));
    }

    @PutMapping("/materials/{id}")
    @PreAuthorize("hasAuthority('m4:material:update')")
    @Audit(module = "供应商与材料", action = "编辑材料档案")
    public ApiResponse<MaterialVo> updateMaterial(@PathVariable Long id,
                                                  @Valid @RequestBody MaterialSaveRequest request) {
        return ApiResponse.ok(archiveService.updateMaterial(id, request));
    }
}
