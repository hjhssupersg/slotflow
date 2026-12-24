package com.slotflow.common.api;

import com.slotflow.common.web.RequestIdFilter;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> {

    private int code;
    private String msg;
    private T data;
    private String requestId;

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.OK.getCode(), ErrorCode.OK.getDefaultMessage(), data, currentRequestId());
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getDefaultMessage(), null, currentRequestId());
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        String finalMsg = (message == null || message.isBlank()) ? errorCode.getDefaultMessage() : message;
        return new Result<>(errorCode.getCode(), finalMsg, null, currentRequestId());
    }

    private static String currentRequestId() {
        return MDC.get(RequestIdFilter.MDC_REQUEST_ID);
    }
}
