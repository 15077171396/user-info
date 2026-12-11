package com.wxl.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "新增角色请求")
public record RoleCreateRequest(
        @Schema(description = "角色名称", example = "运营人员")
        @NotBlank(message = "角色名称不能为空")
        @Size(max = 50, message = "角色名称长度不能超过 50 个字符")
        String roleName,

        @Schema(description = "角色标识，字母开头，仅含字母、数字、下划线", example = "operator")
        @NotBlank(message = "角色标识不能为空")
        @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{0,49}$",
                message = "角色标识需以字母开头，仅含字母、数字、下划线，最长 50 个字符")
        String roleKey,

        @Schema(description = "显示顺序，默认 0", example = "0")
        @Min(value = 0, message = "排序不能小于 0")
        Integer sort,

        @Schema(description = "状态：1-正常 2-禁用，默认 1", example = "1")
        @Min(value = 1, message = "状态只能为 1、2")
        @Max(value = 2, message = "状态只能为 1、2")
        Integer status,

        @Schema(description = "备注")
        @Size(max = 255, message = "备注长度不能超过 255 个字符")
        String remark) {
}
