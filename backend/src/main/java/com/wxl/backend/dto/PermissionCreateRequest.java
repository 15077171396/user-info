package com.wxl.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "新增权限请求")
public record PermissionCreateRequest(
        @Schema(description = "父权限ID，0 或空表示根节点", example = "0")
        Long parentId,

        @Schema(description = "权限名称", example = "用户管理")
        @NotBlank(message = "权限名称不能为空")
        @Size(max = 50, message = "权限名称长度不能超过 50 个字符")
        String permissionName,

        @Schema(description = "类型：1-目录 2-菜单 3-按钮", example = "2")
        @NotNull(message = "权限类型不能为空")
        @Min(value = 1, message = "权限类型只能为 1、2、3")
        @Max(value = 3, message = "权限类型只能为 1、2、3")
        Integer type,

        @Schema(description = "权限标识，按钮必填", example = "system:user:list")
        @Size(max = 100, message = "权限标识长度不能超过 100 个字符")
        String perms,

        @Schema(description = "路由地址，目录/菜单必填", example = "/system/user")
        @Size(max = 200, message = "路由地址长度不能超过 200 个字符")
        String path,

        @Schema(description = "前端组件路径，菜单必填", example = "system/UserView")
        @Size(max = 255, message = "组件路径长度不能超过 255 个字符")
        String component,

        @Schema(description = "菜单图标", example = "User")
        @Size(max = 100, message = "图标长度不能超过 100 个字符")
        String icon,

        @Schema(description = "显示顺序，默认 0", example = "0")
        @Min(value = 0, message = "排序不能小于 0")
        Integer sort,

        @Schema(description = "是否显示：0-隐藏 1-显示，默认 1", example = "1")
        @Min(value = 0, message = "是否显示只能为 0、1")
        @Max(value = 1, message = "是否显示只能为 0、1")
        Integer visible,

        @Schema(description = "状态：1-正常 2-禁用，默认 1", example = "1")
        @Min(value = 1, message = "状态只能为 1、2")
        @Max(value = 2, message = "状态只能为 1、2")
        Integer status) {
}
