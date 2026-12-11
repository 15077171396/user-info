package com.wxl.backend.dto;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Schema(description = "角色信息")
public record RoleVO(
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "角色ID") Long roleId,
        @Schema(description = "角色名称") String roleName,
        @Schema(description = "角色标识") String roleKey,
        @Schema(description = "显示顺序") Integer sort,
        @Schema(description = "状态：1-正常 2-禁用") Integer status,
        @Schema(description = "备注") String remark,
        @Schema(description = "创建时间") LocalDateTime createTime,
        @Schema(description = "更新时间") LocalDateTime updateTime) {
}
