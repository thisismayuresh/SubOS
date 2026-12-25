package com.subos.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidReferralException extends ApiException {

    public InvalidReferralException(String message) {
        super(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REFERRAL, message);
    }
}
