package com.concrete.platform.modules.system.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class UserDtos {

    private UserDtos() {
    }

    public record UserVo(
            Long id,
            String username,
            String realName,
            String phone,
            String email,
            String status,
            Long orgId,
            String orgName,
            Long siteId,
            String siteName,
            List<RoleDtos.RoleBrief> roles,
            List<Long> roleIds,
            Instant lastLoginAt,
            Instant createdAt
    ) {
    }

    public record UserCreateRequest(
            @NotBlank(message = "用户名不能为空")
            @Pattern(regexp = "^[a-zA-Z0-9_.-]{3,32}$", message = "用户名需为 3-32 位字母、数字、下划线、点或短横线")
            String username,
            @NotBlank(message = "初始密码不能为空")
            @Size(min = 8, max = 64, message = "密码长度需为 8-64 位")
            String password,
            @NotBlank(message = "姓名不能为空")
            @Size(max = 64, message = "姓名长度不能超过 64 位")
            String realName,
            @Size(max = 32, message = "手机号长度不能超过 32 位")
            String phone,
            @Email(message = "邮箱格式不正确")
            @Size(max = 128, message = "邮箱长度不能超过 128 位")
            String email,
            @NotNull(message = "所属组织不能为空")
            Long orgId,
            Long siteId,
            List<Long> roleIds
    ) {
    }

    public record UserUpdateRequest(
            @NotBlank(message = "姓名不能为空")
            @Size(max = 64, message = "姓名长度不能超过 64 位")
            String realName,
            @Size(max = 32, message = "手机号长度不能超过 32 位")
            String phone,
            @Email(message = "邮箱格式不正确")
            @Size(max = 128, message = "邮箱长度不能超过 128 位")
            String email,
            @NotNull(message = "所属组织不能为空")
            Long orgId,
            Long siteId,
            List<Long> roleIds
    ) {
    }

    public record StatusUpdateRequest(
            @NotBlank(message = "状态不能为空")
            String status
    ) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "新密码不能为空")
            @Size(min = 8, max = 64, message = "密码长度需为 8-64 位")
            String password
    ) {
    }
}
