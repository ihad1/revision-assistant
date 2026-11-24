package com.revision.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ErrorCode {

    SUCCESS(0, "成功"),
    PARAM_ERROR(1001, "参数错误"),
    UNSUPPORTED_TYPE(1002, "类型不支持"),
    FILE_TOO_LARGE(1003, "文件过大"),
    QUOTA_EXCEEDED(1004, "配额超限"),
    NOT_FOUND(2001, "资源不存在"),
    STATUS_NOT_ALLOWED(2002, "状态不允许"),
    PARSE_FAILED(3001, "解析失败"),
    NO_RELEVANT_CONTENT(3002, "课件中无相关内容"),
    NO_AVAILABLE_FILE(3003, "无可用课件"),
    MODEL_CALL_FAILED(4001, "模型调用失败"),
    INTERNAL_ERROR(5000, "服务器内部错误");

    private final int code;
    private final String message;

}
