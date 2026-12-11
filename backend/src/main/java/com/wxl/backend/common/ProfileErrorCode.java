package com.wxl.backend.common;

/**
 * 个人中心模块业务错误码，从 3000 起。
 */
public enum ProfileErrorCode implements ErrorCode {

    AVATAR_EMPTY(3001, "请选择要上传的头像"),
    AVATAR_TYPE_UNSUPPORTED(3002, "仅支持 jpg、jpeg、png、gif、webp 格式"),
    AVATAR_UPLOAD_FAILED(3003, "头像上传失败，请稍后重试"),
    AVATAR_TOO_LARGE(3004, "头像大小不能超过 2MB");

    private final int code;
    private final String message;

    ProfileErrorCode(int code, String message) {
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
