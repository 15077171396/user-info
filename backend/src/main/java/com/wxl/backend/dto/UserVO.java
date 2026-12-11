package com.wxl.backend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Schema(description = "用户信息（邮箱已脱敏）")
public record UserVO(
        @JsonSerialize(using = ToStringSerializer.class)
        @Schema(description = "用户ID", example = "1849234567890123456") Long userId,
        @Schema(description = "昵称", example = "张三") String nickname,
        @Schema(description = "头像URL") String avatar,
        @Schema(description = "个人简介") String bio,
        @Schema(description = "性别：0-未知 1-男 2-女", example = "0") Integer gender,
        @Schema(description = "生日") LocalDate birthday,
        @Schema(description = "个人标签") List<String> tags,
        @Schema(description = "兼容字段：拥有 admin 角色返回 admin，否则返回 user") String role,
        @Schema(description = "用户角色列表") List<RoleBriefVO> roles,
        @Schema(description = "状态：1-正常 2-禁用 3-锁定", example = "1") Integer status,
        @Schema(description = "邮箱（脱敏）", example = "zh***@qq.com") String email,
        @Schema(description = "创建时间") LocalDateTime createdAt,
        @Schema(description = "更新时间") LocalDateTime updatedAt,
        @Schema(description = "最后登录时间") LocalDateTime lastLoginAt,
        @Schema(description = "锁定截止时间") LocalDateTime lockedUntil) {
}
