package com.buckme.common;

import org.springframework.http.HttpStatus;

public class BuckMeException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public BuckMeException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
