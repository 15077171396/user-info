package com.wxl.backend.common;

/**
 * 角色模块业务错误码，从 4000 起。
 */
public enum RoleErrorCode implements ErrorCode {

    ROLE_NOT_FOUND(4001, "角色不存在"),
    ROLE_KEY_DUPLICATED(4002, "角色标识已存在"),
    ROLE_ASSIGNED_TO_USER(4003, "角色已分配给用户，无法删除"),
    BUILT_IN_ROLE_PROTECTED(4004, "内置管理员角色不允许删除或修改标识"),
    ROLE_DISABLED(4005, "角色已禁用");

    private final int code;
    private final String message;

    RoleErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
