package com.tsdb.common.enums;

public enum AggregationType {

    COUNT("count"),
    SUM("sum"),
    AVG("avg"),
    MIN("min"),
    MAX("max"),
    FIRST("first"),
    LAST("last"),
    MEDIAN("median"),
    PERCENTILE("percentile"),
    DERIVATIVE("derivative"),
    NON_NEGATIVE_DERIVATIVE("non_negative_derivative");

    private final String functionName;

    AggregationType(String functionName) {
        this.functionName = functionName;
    }

    public String getFunctionName() {
        return functionName;
    }

    public static AggregationType fromFunctionName(String functionName) {
        for (AggregationType type : values()) {
            if (type.functionName.equalsIgnoreCase(functionName)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown aggregation function: " + functionName);
    }
}
