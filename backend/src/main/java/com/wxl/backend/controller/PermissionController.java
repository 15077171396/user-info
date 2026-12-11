package com.wxl.backend.controller;

import java.util.List;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.wxl.backend.common.Result;
import com.wxl.backend.dto.PermissionCreateRequest;
import com.wxl.backend.dto.PermissionUpdateRequest;
import com.wxl.backend.dto.PermissionVO;
import com.wxl.backend.service.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "权限管理", description = "目录、菜单、按钮权限树维护")
@RestController
@RequestMapping("/api/permissions")
public class PermissionController {

    private final PermissionService permissionService;

    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Operation(summary = "权限树", description = "返回全部目录、菜单、按钮，按显示顺序排列")
    @SaCheckPermission("system:permission:list")
    @GetMapping("/tree")
    public Result<List<PermissionVO>> tree() {
        return Result.success(permissionService.tree());
    }

    @Operation(summary = "权限详情")
    @SaCheckPermission("system:permission:list")
    @GetMapping("/{permissionId}")
    public Result<PermissionVO> detail(@PathVariable Long permissionId) {
        return Result.success(permissionService.detail(permissionId));
    }

    @Operation(summary = "新增权限", description = "目录需路由地址；菜单需路由地址和组件路径；按钮需权限标识")
    @SaCheckPermission("system:permission:add")
    @PostMapping
    public Result<PermissionVO> create(@Valid @RequestBody PermissionCreateRequest request) {
        return Result.success(permissionService.create(request));
    }

    @Operation(summary = "编辑权限", description = "父节点不能是按钮，不能挂到自身或子孙节点下")
    @SaCheckPermission("system:permission:edit")
    @PutMapping("/{permissionId}")
    public Result<PermissionVO> update(@PathVariable Long permissionId,
                                       @Valid @RequestBody PermissionUpdateRequest request) {
        return Result.success(permissionService.update(permissionId, request));
    }

    @Operation(summary = "删除权限", description = "存在子权限时不可删除，删除时同步清理角色权限关联")
    @SaCheckPermission("system:permission:delete")
    @DeleteMapping("/{permissionId}")
    public Result<Void> delete(@PathVariable Long permissionId) {
        permissionService.delete(permissionId);
        return Result.success();
    }
}
