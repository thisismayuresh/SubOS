package com.subos.lottery.common.exception;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;

public class InsufficientBalanceException extends ApiException {

    public InsufficientBalanceException(BigDecimal required, BigDecimal available) {
        super(
                HttpStatus.UNPROCESSABLE_ENTITY,
                ErrorCode.INSUFFICIENT_BALANCE,
                "Insufficient gambling units: required " + required.stripTrailingZeros().toPlainString()
                        + " but wallet has " + available.stripTrailingZeros().toPlainString()
        );
    }
}
