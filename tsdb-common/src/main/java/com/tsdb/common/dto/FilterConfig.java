package com.tsdb.common.dto;

import java.util.ArrayList;
import java.util.List;

public class FilterConfig {

    private List<FilterCondition> conditions;
    private LogicalOperator logicalOperator;

    public FilterConfig() {
        this.conditions = new ArrayList<>();
        this.logicalOperator = LogicalOperator.AND;
    }

    public FilterConfig(List<FilterCondition> conditions) {
        this.conditions = conditions;
        this.logicalOperator = LogicalOperator.AND;
    }

    public static FilterConfig of(FilterCondition... conditions) {
        FilterConfig config = new FilterConfig();
        for (FilterCondition condition : conditions) {
            config.conditions.add(condition);
        }
        return config;
    }

    public List<FilterCondition> getConditions() {
        return conditions;
    }

    public void setConditions(List<FilterCondition> conditions) {
        this.conditions = conditions;
    }

    public LogicalOperator getLogicalOperator() {
        return logicalOperator;
    }

    public void setLogicalOperator(LogicalOperator logicalOperator) {
        this.logicalOperator = logicalOperator;
    }

    public void addCondition(FilterCondition condition) {
        this.conditions.add(condition);
    }

    public enum LogicalOperator {
        AND, OR
    }

    public enum ComparisonOperator {
        EQ("="),
        NEQ("!="),
        GT(">"),
        GTE(">="),
        LT("<"),
        LTE("<="),
        IN("IN"),
        NOT_IN("NOT IN"),
        LIKE("LIKE"),
        REGEX("=~"),
        NOT_REGEX("!~");

        private final String symbol;

        ComparisonOperator(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }
    }

    public static class FilterCondition {
        private String field;
        private ComparisonOperator operator;
        private Object value;

        public FilterCondition() {
        }

        public FilterCondition(String field, ComparisonOperator operator, Object value) {
            this.field = field;
            this.operator = operator;
            this.value = value;
        }

        public static FilterCondition eq(String field, Object value) {
            return new FilterCondition(field, ComparisonOperator.EQ, value);
        }

        public static FilterCondition gt(String field, Object value) {
            return new FilterCondition(field, ComparisonOperator.GT, value);
        }

        public static FilterCondition gte(String field, Object value) {
            return new FilterCondition(field, ComparisonOperator.GTE, value);
        }

        public static FilterCondition lt(String field, Object value) {
            return new FilterCondition(field, ComparisonOperator.LT, value);
        }

        public static FilterCondition lte(String field, Object value) {
            return new FilterCondition(field, ComparisonOperator.LTE, value);
        }

        public String getField() {
            return field;
        }

        public void setField(String field) {
            this.field = field;
        }

        public ComparisonOperator getOperator() {
            return operator;
        }

        public void setOperator(ComparisonOperator operator) {
            this.operator = operator;
        }

        public Object getValue() {
            return value;
        }

        public void setValue(Object value) {
            this.value = value;
        }
    }
}
