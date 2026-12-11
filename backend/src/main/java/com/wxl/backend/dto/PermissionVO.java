package com.wxl.backend.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Schema(description = "权限信息（目录/菜单/按钮）")
public record PermissionVO(
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "权限ID") Long permissionId,
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "父权限ID，0 表示根节点") Long parentId,
        @Schema(description = "权限名称") String permissionName,
        @Schema(description = "类型：1-目录 2-菜单 3-按钮") Integer type,
        @Schema(description = "权限标识，如 system:user:list") String perms,
        @Schema(description = "路由地址") String path,
        @Schema(description = "前端组件路径") String component,
        @Schema(description = "菜单图标") String icon,
        @Schema(description = "显示顺序") Integer sort,
        @Schema(description = "是否显示：0-隐藏 1-显示") Integer visible,
        @Schema(description = "状态：1-正常 2-禁用") Integer status,
        @Schema(description = "创建时间") LocalDateTime createTime,
        @Schema(description = "更新时间") LocalDateTime updateTime,
        @Schema(description = "子权限，树形接口返回") List<PermissionVO> children) {
}
