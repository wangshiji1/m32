package com.tsdb.common.exception;

public class QueryParseException extends RuntimeException {

    public QueryParseException(String message) {
        super(message);
    }

    public QueryParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
