package com.subos.lottery.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidReferralException extends ApiException {

    public InvalidReferralException(String message) {
        super(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REFERRAL, message);
    }
}
