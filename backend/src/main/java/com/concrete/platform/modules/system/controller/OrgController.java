package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgNode;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgOption;
import com.concrete.platform.modules.system.dto.OrgDtos.OrgSaveRequest;
import com.concrete.platform.modules.system.service.OrgService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/system/orgs")
public class OrgController {

    private final OrgService orgService;

    public OrgController(OrgService orgService) {
        this.orgService = orgService;
    }

    @GetMapping("/tree")
    public ApiResponse<List<OrgNode>> tree() {
        return ApiResponse.ok(orgService.tree());
    }

    @GetMapping("/options")
    public ApiResponse<List<OrgOption>> options(@RequestParam(required = false) String orgType) {
        return ApiResponse.ok(orgService.options(orgType));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:org:create')")
    @Audit(module = "组织与站点", action = "新增组织")
    public ApiResponse<OrgNode> create(@Valid @RequestBody OrgSaveRequest request) {
        return ApiResponse.ok(orgService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:org:update')")
    @Audit(module = "组织与站点", action = "编辑组织")
    public ApiResponse<OrgNode> update(@PathVariable Long id, @Valid @RequestBody OrgSaveRequest request) {
        return ApiResponse.ok(orgService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:org:delete')")
    @Audit(module = "组织与站点", action = "删除组织")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        orgService.delete(id);
        return ApiResponse.ok();
    }
}
