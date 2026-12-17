package com.concrete.platform.modules.system.controller;

import com.concrete.platform.common.ApiResponse;
import com.concrete.platform.common.PageResult;
import com.concrete.platform.framework.audit.Audit;
import com.concrete.platform.modules.system.dto.UserDtos.ResetPasswordRequest;
import com.concrete.platform.modules.system.dto.UserDtos.StatusUpdateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserCreateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserUpdateRequest;
import com.concrete.platform.modules.system.dto.UserDtos.UserVo;
import com.concrete.platform.modules.system.service.UserService;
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

@RestController
@RequestMapping("/api/system/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:user:list')")
    public ApiResponse<PageResult<UserVo>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) Long siteId) {
        return ApiResponse.ok(userService.page(page, size, keyword, status, orgId, siteId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:list')")
    public ApiResponse<UserVo> get(@PathVariable Long id) {
        return ApiResponse.ok(userService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:user:create')")
    @Audit(module = "用户管理", action = "新增用户")
    public ApiResponse<UserVo> create(@Valid @RequestBody UserCreateRequest request) {
        return ApiResponse.ok(userService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:update')")
    @Audit(module = "用户管理", action = "编辑用户")
    public ApiResponse<UserVo> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return ApiResponse.ok(userService.update(id, request));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system:user:update')")
    @Audit(module = "用户管理", action = "变更用户状态")
    public ApiResponse<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request) {
        userService.updateStatus(id, request);
        return ApiResponse.ok();
    }

    @PutMapping("/{id}/password/reset")
    @PreAuthorize("hasAuthority('system:user:reset')")
    @Audit(module = "用户管理", action = "重置用户密码")
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request.password());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:delete')")
    @Audit(module = "用户管理", action = "删除用户")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ApiResponse.ok();
    }
}
