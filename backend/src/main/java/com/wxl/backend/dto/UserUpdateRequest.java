package com.wxl.backend.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

@Schema(description = "编辑用户请求")
public record UserUpdateRequest(
        @Schema(description = "昵称", example = "张三")
        @NotBlank(message = "昵称不能为空")
        @Size(max = 64, message = "昵称长度不能超过 64 个字符")
        String nickname,

        @Schema(description = "头像URL，传空可清除")
        @Size(max = 255, message = "头像地址长度不能超过 255 个字符")
        String avatar,

        @Schema(description = "个人简介")
        @Size(max = 255, message = "个人简介长度不能超过 255 个字符")
        String bio,

        @Schema(description = "性别：0-未知 1-男 2-女", example = "0")
        @Min(value = 0, message = "性别只能为 0、1、2")
        @Max(value = 2, message = "性别只能为 0、1、2")
        Integer gender,

        @Schema(description = "生日", example = "2000-01-01")
        @Past(message = "生日不能晚于今天")
        LocalDate birthday,

        @Schema(description = "个人标签，最多 10 个，每个不超过 20 字")
        @Size(max = 10, message = "标签最多 10 个")
        List<@NotBlank(message = "标签不能为空") @Size(max = 20, message = "单个标签不超过 20 字") String> tags,

        @Schema(description = "角色ID列表，null 表示不修改，空数组表示清空")
        List<Long> roleIds,

        @Schema(description = "状态：1-正常 2-禁用 3-锁定", example = "1")
        @NotNull(message = "状态不能为空")
        @Min(value = 1, message = "状态只能为 1、2、3")
        @Max(value = 3, message = "状态只能为 1、2、3")
        Integer status) {
}
