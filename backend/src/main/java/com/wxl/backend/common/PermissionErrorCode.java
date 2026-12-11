package com.wxl.backend.common;

/**
 * 权限模块业务错误码，从 5000 起。
 */
public enum PermissionErrorCode implements ErrorCode {

    PERMISSION_NOT_FOUND(5001, "权限不存在"),
    PERMISSION_PARENT_INVALID(5002, "父权限不存在或类型不合法"),
    PERMISSION_CYCLE(5003, "不能将权限移动到自身或其子权限下"),
    PERMISSION_HAS_CHILDREN(5004, "存在子权限，无法执行该操作"),
    PERMISSION_PERMS_DUPLICATED(5005, "权限标识已存在");

    private final int code;
    private final String message;

    PermissionErrorCode(int code, String message) {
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
