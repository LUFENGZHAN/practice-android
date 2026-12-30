package com.practice.study.network;

/** 后端业务异常：code 与后端统一响应结构一致（401 未登录/被顶下线，403 无权限，400 参数或业务错误） */
public class ApiException extends Exception {

    private final int code;

    public ApiException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public boolean isUnauthorized() {
        return code == 401;
    }
}
