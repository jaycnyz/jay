package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.modules.system.dto.PermissionDtos.PermissionVo;
import com.concrete.platform.modules.system.service.PermissionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/permissions")
public class PermissionController {

    private final PermissionService permissionService;

    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @GetMapping("/tree")
    @PreAuthorize("hasAnyAuthority('system:role:list','system:role:create','system:role:update')")
    public ApiResponse<List<PermissionVo>> tree() {
        return ApiResponse.ok(permissionService.tree());
    }
}
