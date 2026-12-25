package com.subos.lottery.common.exception;

import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends ApiException {

    public RateLimitExceededException(long retryAfterSeconds) {
        super(
                HttpStatus.TOO_MANY_REQUESTS,
                ErrorCode.RATE_LIMIT_EXCEEDED,
                "Too many requests. Retry after " + Math.max(retryAfterSeconds, 1) + " seconds."
        );
    }
}
