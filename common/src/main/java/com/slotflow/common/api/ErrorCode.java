package com.slotflow.common.api;

import lombok.Getter;

@Getter
public enum ErrorCode {

    OK(0, "ok"),
    PARAM_ERROR(40001, "参数错误"),
    UNAUTHORIZED(40101, "未登录或 token 已过期"),
    FORBIDDEN(40301, "无权限"),
    RATE_LIMITED(42901, "请求过于频繁，请稍后重试"),
    INTERNAL_ERROR(50000, "系统繁忙，请稍后重试"),

    SLOT_FULL(1001, "名额已满"),
    ALREADY_ENROLLED(1002, "已报名"),
    BLACKLISTED(1003, "账号已被限制报名"),
    INVALID_STATE_TRANSITION(1004, "非法状态流转"),
    WAITLIST_NOT_ALLOWED(1005, "不可加入候补（名额未满或已占名额）"),
    CONFIRM_WINDOW_EXPIRED(1006, "确认窗口已过"),
    PRECONDITION_FAILED(1007, "前置条件已失效"),
    EVENT_NOT_OPEN(1008, "活动未开放或已结束");

    private final int code;
    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
