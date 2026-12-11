package com.wxl.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Schema(description = "角色简要信息")
public record RoleBriefVO(
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "角色ID") Long roleId,
        @Schema(description = "角色名称") String roleName,
        @Schema(description = "角色标识") String roleKey) {
}
