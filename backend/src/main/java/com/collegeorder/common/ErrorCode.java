package com.collegeorder.common;

import lombok.Getter;

/**
 * 业务错误码。code 为业务码，httpStatus 为对应 HTTP 状态。
 */
@Getter
public enum ErrorCode {

    OK(0, 200),
    BAD_REQUEST(40000, 400),
    UNAUTHORIZED(40100, 401),
    INVALID_CREDENTIALS(40101, 401),
    TOKEN_INVALID(40102, 401),
    FORBIDDEN(40300, 403),
    NOT_FOUND(40400, 404),
    CONFLICT(40900, 409),
    BUSINESS_ERROR(42200, 422),
    TOO_MANY_REQUESTS(42900, 429),
    INTERNAL_ERROR(50000, 500);

    private final int code;
    private final int httpStatus;

    ErrorCode(int code, int httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }
}
