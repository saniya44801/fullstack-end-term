package com.ps12.fractional.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final HttpStatus status;
    private final Object details;

    public BusinessException(ErrorCode errorCode, HttpStatus status, String message) {
        this(errorCode, status, message, null);
    }

    public BusinessException(ErrorCode errorCode, HttpStatus status, String message, Object details) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
        this.details = details;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, errorCode.getDefaultStatus(), message, null);
    }
}
