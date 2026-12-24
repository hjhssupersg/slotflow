package com.slotflow.common;

import com.slotflow.common.api.ErrorCode;
import com.slotflow.common.api.Result;
import com.slotflow.common.constant.RedisKeys;
import com.slotflow.common.exception.BizException;
import com.slotflow.common.exception.GlobalExceptionHandler;
import com.slotflow.common.user.CurrentUser;
import com.slotflow.common.web.RequestIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResultAndExceptionTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void okIncludesRequestIdFromMdc() {
        MDC.put(RequestIdFilter.MDC_REQUEST_ID, "req-123");

        Result<String> result = Result.ok("pong");

        assertEquals(0, result.getCode());
        assertEquals("ok", result.getMsg());
        assertEquals("pong", result.getData());
        assertEquals("req-123", result.getRequestId());
    }

    @Test
    void handleBizExceptionPreservesErrorCode() {
        MDC.put(RequestIdFilter.MDC_REQUEST_ID, "req-456");

        Result<Void> result = handler.handleBizException(new BizException(ErrorCode.SLOT_FULL));

        assertEquals(1001, result.getCode());
        assertEquals("名额已满", result.getMsg());
        assertEquals("req-456", result.getRequestId());
    }

    @Test
    void handleUnexpectedExceptionReturnsInternalError() {
        Result<Void> result = handler.handleUnexpectedException(new RuntimeException("boom"));

        assertEquals(ErrorCode.INTERNAL_ERROR.getCode(), result.getCode());
        assertEquals(ErrorCode.INTERNAL_ERROR.getDefaultMessage(), result.getMsg());
    }

    @Test
    void requireStudentIdThrowsUnauthorizedWhenMissing() {
        CurrentUser anonymous = new CurrentUser() {
            @Override
            public Long getStudentId() {
                return null;
            }

            @Override
            public String getName() {
                return null;
            }

            @Override
            public String getRole() {
                return null;
            }
        };

        BizException ex = assertThrows(BizException.class, anonymous::requireStudentId);
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    @Test
    void redisKeyTemplatesMatchDesign() {
        assertEquals("event:42:stock", RedisKeys.eventStock(42));
        assertEquals("event:42:users", RedisKeys.eventUsers(42));
        assertEquals("login:token:abc", RedisKeys.loginToken("abc"));
        assertEquals("login:fail:20260001", RedisKeys.loginFail("20260001"));
    }
}
