package com.concrete.platform.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class RoleDtos {

    private RoleDtos() {
    }

    public record RoleBrief(Long id, String code, String name) {
    }

    public record RoleVo(
            Long id,
            String code,
            String name,
            String description,
            String dataScope,
            String status,
            Boolean builtIn,
            List<Long> permissionIds,
            Instant createdAt
    ) {
    }

    public record RoleSaveRequest(
            @NotBlank(message = "角色编码不能为空")
            @Size(max = 64, message = "角色编码长度不能超过 64 位")
            String code,
            @NotBlank(message = "角色名称不能为空")
            @Size(max = 64, message = "角色名称长度不能超过 64 位")
            String name,
            @Size(max = 255, message = "角色描述长度不能超过 255 位")
            String description,
            @NotBlank(message = "数据范围不能为空")
            String dataScope,
            String status,
            List<Long> permissionIds
    ) {
    }
}
