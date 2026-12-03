package com.ps12.fractional.common.error;

import org.springframework.http.HttpStatus;

import java.time.Instant;

public record ApiError(Instant timestamp, int status, String code, String message, Object details) {

    public static ApiError of(HttpStatus status, ErrorCode code, String message, Object details) {
        return new ApiError(Instant.now(), status.value(), code.name(), message, details);
    }
}
