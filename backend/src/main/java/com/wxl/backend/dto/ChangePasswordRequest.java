package com.wxl.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "修改密码请求")
public record ChangePasswordRequest(
        @Schema(description = "原密码")
        @NotBlank(message = "原密码不能为空")
        String oldPassword,

        @Schema(description = "新密码，8-16 位且同时包含字母和数字", example = "abc12345")
        @NotBlank(message = "新密码不能为空")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S{8,16}$",
                message = "新密码需 8-16 位且同时包含字母和数字，不能有空格")
        String newPassword,

        @Schema(description = "确认新密码")
        @NotBlank(message = "确认密码不能为空")
        String confirmPassword) {
}
