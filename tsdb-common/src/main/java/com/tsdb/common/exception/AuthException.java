package com.tsdb.common.exception;

public class AuthException extends RuntimeException {

    private int errorCode;

    public AuthException(String message) {
        super(message);
        this.errorCode = 401;
    }

    public AuthException(String message, int errorCode) {
        super(message);
        this.errorCode = errorCode;
    }

    public AuthException(String message, Throwable cause) {
        super(message, cause);
        this.errorCode = 401;
    }

    public int getErrorCode() {
        return errorCode;
    }
}
