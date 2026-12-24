package com.slotflow.common.user;

import com.slotflow.common.api.ErrorCode;
import com.slotflow.common.exception.BizException;

/**
 * Abstraction for resolving the authenticated student identity.
 * Business modules must never accept student_id from request parameters.
 */
public interface CurrentUser {

    Long getStudentId();

    String getName();

    String getRole();

    default long requireStudentId() {
        Long studentId = getStudentId();
        if (studentId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return studentId;
    }
}
