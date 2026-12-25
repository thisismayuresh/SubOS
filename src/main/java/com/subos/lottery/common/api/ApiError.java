package com.subos.lottery.common.api;

import java.util.List;

public record ApiError(
        long timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        List<FieldViolation> fieldErrors
) {

    public static ApiError of(int status, String error, String code, String message, String path) {
        return new ApiError(System.currentTimeMillis(), status, error, code, message, path, null);
    }

    public static ApiError of(
            int status,
            String error,
            String code,
            String message,
            String path,
            List<FieldViolation> fieldErrors
    ) {
        return new ApiError(System.currentTimeMillis(), status, error, code, message, path, fieldErrors);
    }
}
