package com.subos.common.exception;

import org.springframework.http.HttpStatus;

public class QuotaExceededException extends ApiException {

    public QuotaExceededException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.QUOTA_EXCEEDED, message);
    }
}
