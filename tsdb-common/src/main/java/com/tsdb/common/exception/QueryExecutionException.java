package com.tsdb.common.exception;

public class QueryExecutionException extends RuntimeException {

    private String sourceType;
    private String metricName;

    public QueryExecutionException(String message) {
        super(message);
    }

    public QueryExecutionException(String message, Throwable cause) {
        super(message, cause);
    }

    public QueryExecutionException(String message, String sourceType, String metricName) {
        super(message);
        this.sourceType = sourceType;
        this.metricName = metricName;
    }

    public QueryExecutionException(String message, Throwable cause, String sourceType, String metricName) {
        super(message, cause);
        this.sourceType = sourceType;
        this.metricName = metricName;
    }

    public String getSourceType() {
        return sourceType;
    }

    public String getMetricName() {
        return metricName;
    }
}
