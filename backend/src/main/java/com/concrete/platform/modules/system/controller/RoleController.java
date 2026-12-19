package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleBrief;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleSaveRequest;
import com.concrete.platform.modules.system.dto.RoleDtos.RoleVo;
import com.concrete.platform.modules.system.service.RoleService;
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
@RequestMapping("/api/system/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:role:list')")
    public ApiResponse<List<RoleVo>> list(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(roleService.list(keyword));
    }

    @GetMapping("/options")
    public ApiResponse<List<RoleBrief>> options() {
        return ApiResponse.ok(roleService.options());
    }


    @PostMapping
    @PreAuthorize("hasAuthority('system:role:create')")
    @Audit(module = "角色管理", action = "新增角色")
    public ApiResponse<RoleVo> create(@Valid @RequestBody RoleSaveRequest request) {
        return ApiResponse.ok(roleService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:update')")
    @Audit(module = "角色管理", action = "编辑角色")
    public ApiResponse<RoleVo> update(@PathVariable Long id, @Valid @RequestBody RoleSaveRequest request) {
        return ApiResponse.ok(roleService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:role:delete')")
    @Audit(module = "角色管理", action = "删除角色")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return ApiResponse.ok();
    }
}
