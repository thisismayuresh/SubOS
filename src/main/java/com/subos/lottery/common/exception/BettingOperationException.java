package com.subos.lottery.common.exception;

import org.springframework.http.HttpStatus;

public class BettingOperationException extends ApiException {

    public BettingOperationException(HttpStatus status, String message) {
        super(status, ErrorCode.BETTING_OPERATION_FAILED, message);
    }

    public static BettingOperationException badRequest(String message) {
        return new BettingOperationException(HttpStatus.BAD_REQUEST, message);
    }

    public static BettingOperationException conflict(String message) {
        return new BettingOperationException(HttpStatus.CONFLICT, message);
    }
}
