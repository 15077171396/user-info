package com.wxl.backend.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Schema(description = "登录用户信息")
public record UserInfo(
        // 雪花 ID 超出 JS 安全整数范围，序列化成字符串
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "用户ID", example = "1849234567890123456") Long userId,
        @Schema(description = "昵称", example = "123456") String nickname,
        @Schema(description = "头像URL") String avatar,
        @Schema(description = "个人简介") String bio,
        @Schema(description = "性别：0-未知 1-男 2-女") Integer gender,
        @Schema(description = "生日") LocalDate birthday,
        @Schema(description = "个人标签") List<String> tags,
        @Schema(description = "兼容字段：拥有 admin 角色返回 admin，否则返回 user") String role,
        @Schema(description = "角色标识列表") List<String> roles,
        @Schema(description = "邮箱", example = "123456@qq.com") String email) {
}
