package com.wxl.backend.controller;

import java.util.List;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.wxl.backend.common.Result;
import com.wxl.backend.dto.PageResult;
import com.wxl.backend.dto.RoleCreateRequest;
import com.wxl.backend.dto.RoleOptionVO;
import com.wxl.backend.dto.RolePageQuery;
import com.wxl.backend.dto.RolePermissionRequest;
import com.wxl.backend.dto.RoleUpdateRequest;
import com.wxl.backend.dto.RoleVO;
import com.wxl.backend.service.RoleService;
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

@Tag(name = "角色管理", description = "角色维护与角色权限分配")
@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @Operation(summary = "分页查询角色", description = "支持角色名称、角色标识模糊匹配与状态过滤")
    @SaCheckPermission("system:role:list")
    @GetMapping
    public Result<PageResult<RoleVO>> page(RolePageQuery query) {
        return Result.success(roleService.page(query));
    }

    @Operation(summary = "角色下拉选项", description = "仅返回启用状态的角色，按显示顺序排列")
    @SaCheckPermission("system:role:list")
    @GetMapping("/options")
    public Result<List<RoleOptionVO>> options() {
        return Result.success(roleService.options());
    }

    @Operation(summary = "角色详情")
    @SaCheckPermission("system:role:list")
    @GetMapping("/{roleId}")
    public Result<RoleVO> detail(@PathVariable Long roleId) {
        return Result.success(roleService.detail(roleId));
    }

    @Operation(summary = "新增角色", description = "角色标识唯一，内置 admin 角色不可重复创建")
    @SaCheckPermission("system:role:add")
    @PostMapping
    public Result<RoleVO> create(@Valid @RequestBody RoleCreateRequest request) {
        return Result.success(roleService.create(request));
    }

    @Operation(summary = "编辑角色", description = "内置 admin 角色的标识不可修改")
    @SaCheckPermission("system:role:edit")
    @PutMapping("/{roleId}")
    public Result<RoleVO> update(@PathVariable Long roleId, @Valid @RequestBody RoleUpdateRequest request) {
        return Result.success(roleService.update(roleId, request));
    }

    @Operation(summary = "批量删除角色", description = "请求体为角色ID数组；已分配给用户的角色不可删除")
    @SaCheckPermission("system:role:delete")
    @DeleteMapping
    public Result<Void> batchDelete(@RequestBody List<Long> roleIds) {
        roleService.batchDelete(roleIds);
        return Result.success();
    }

    @Operation(summary = "查询角色已分配的权限ID")
    @SaCheckPermission("system:role:list")
    @GetMapping("/{roleId}/permissions")
    public Result<List<String>> permissionIds(@PathVariable Long roleId) {
        // 雪花 ID 超出 JS 安全整数范围，统一转字符串返回
        return Result.success(roleService.permissionIds(roleId).stream().map(String::valueOf).toList());
    }

    @Operation(summary = "分配角色权限", description = "全量覆盖，传空数组表示清空")
    @SaCheckPermission("system:role:assign")
    @PutMapping("/{roleId}/permissions")
    public Result<Void> assignPermissions(@PathVariable Long roleId,
                                          @RequestBody RolePermissionRequest request) {
        roleService.assignPermissions(roleId, request.permissionIds());
        return Result.success();
    }
}
