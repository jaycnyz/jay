package com.concrete.platform.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {
    }

    public record LoginResponse(
            String token,
            String tokenType,
            long expiresIn,
            Long userId,
            String username,
            String realName,
            boolean mustChangePassword
    ) {
    }

    public record MeResponse(
            Long id,
            String username,
            String realName,
            Long orgId,
            String orgName,
            Long siteId,
            String siteName,
            List<String> roles,
            Set<String> permissions,
            List<PermissionDtos.MenuNode> menus,
            boolean mustChangePassword
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空")
            @Size(min = 8, max = 64, message = "新密码长度需为 8-64 位")
            String newPassword
    ) {
    }
}
