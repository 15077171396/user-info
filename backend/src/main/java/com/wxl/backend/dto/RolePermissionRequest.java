package com.wxl.backend.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "角色权限分配请求")
public record RolePermissionRequest(
        @Schema(description = "权限ID列表，全量覆盖，传空数组表示清空")
        List<Long> permissionIds) {
}
