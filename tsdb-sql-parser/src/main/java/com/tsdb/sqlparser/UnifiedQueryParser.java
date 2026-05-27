package com.tsdb.sqlparser;

import com.tsdb.common.enums.AggregationType;
import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.dto.DownsamplingConfig;
import com.tsdb.common.dto.FilterConfig;
import com.tsdb.common.dto.PaginationConfig;
import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.dto.TimeRange;
import com.tsdb.common.exception.QueryParseException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UnifiedQueryParser {

    private static final Pattern SELECT_PATTERN = Pattern.compile(
            "SELECT\\s+(?<fields>.+?)\\s+FROM\\s+(?<metric>\\S+)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern WHERE_PATTERN = Pattern.compile(
            "WHERE\\s+(?<conditions>.+?)(?=\\s*(ORDER|GROUP|LIMIT|OFFSET|DOWN|SOURCE|CACHE|$))",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TIME_RANGE_PATTERN = Pattern.compile(
            "time\\s*(>=|>|<=|<|==|=)\\s*['\"]?([^'\"\\s]+)['\"]?",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TAG_CONDITION_PATTERN = Pattern.compile(
            "(\\w+)\\s*(=|==|!=|=~|!~)\\s*['\"]?([^'\"\\s]+)['\"]?",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern AGGREGATION_PATTERN = Pattern.compile(
            "(COUNT|SUM|AVG|MIN|MAX|FIRST|LAST|MEDIAN|PERCENTILE|DERIVATIVE)\\s*\\(\\s*(\\*|\\w+)\\s*\\)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern GROUP_BY_TIME_PATTERN = Pattern.compile(
            "GROUP\\s+BY\\s+time\\s*\\(\\s*(\\d+[smhdw])\\s*\\)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern LIMIT_PATTERN = Pattern.compile(
            "LIMIT\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern OFFSET_PATTERN = Pattern.compile(
            "OFFSET\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SOURCE_PATTERN = Pattern.compile(
            "SOURCE\\s*\\(\\s*([^)]+)\\s*\\)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CACHE_PATTERN = Pattern.compile(
            "CACHE\\s*(TRUE|FALSE|\\d+)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ORDER_PATTERN = Pattern.compile(
            "ORDER\\s+BY\\s+(\\w+)\\s*(ASC|DESC)?",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TIME_NOW_PATTERN = Pattern.compile(
            "now\\(\\s*\\)\\s*-\\s*(\\d+[smhdw])",
            Pattern.CASE_INSENSITIVE
    );

    public QueryRequest parse(String query) {
        if (query == null || query.trim().isEmpty()) {
            throw new QueryParseException("Query cannot be null or empty");
        }

        String normalizedQuery = normalizeQuery(query);
        QueryRequest request = new QueryRequest();

        parseSelectClause(normalizedQuery, request);
        parseWhereClause(normalizedQuery, request);
        parseGroupByClause(normalizedQuery, request);
        parseOrderByClause(normalizedQuery, request);
        parseLimitClause(normalizedQuery, request);
        parseOffsetClause(normalizedQuery, request);
        parseSourceClause(normalizedQuery, request);
        parseCacheClause(normalizedQuery, request);

        return request;
    }

    private String normalizeQuery(String query) {
        return query.trim().replaceAll("\\s+", " ");
    }

    private void parseSelectClause(String query, QueryRequest request) {
        Matcher matcher = SELECT_PATTERN.matcher(query);
        if (!matcher.find()) {
            throw new QueryParseException("Invalid query: missing SELECT or FROM clause");
        }

        String fieldsStr = matcher.group("fields").trim();
        String metric = matcher.group("metric").trim();

        request.setMetric(metric);

        Matcher aggMatcher = AGGREGATION_PATTERN.matcher(fieldsStr);
        if (aggMatcher.find()) {
            String funcName = aggMatcher.group(1).toUpperCase();
            String field = aggMatcher.group(2);
            request.setAggregation(AggregationType.valueOf(funcName));
            if (!"*".equals(field)) {
                request.setAggregationField(field);
            }
        } else {
            String[] fieldArray = fieldsStr.split("\\s*,\\s*");
            List<String> fields = new ArrayList<>();
            for (String field : fieldArray) {
                field = field.trim();
                if (!field.isEmpty() && !"*".equals(field)) {
                    fields.add(field);
                }
            }
            if (!fields.isEmpty()) {
                request.setFields(fields);
            }
        }
    }

    private void parseWhereClause(String query, QueryRequest request) {
        Matcher matcher = WHERE_PATTERN.matcher(query);
        if (!matcher.find()) {
            return;
        }

        String conditionsStr = matcher.group("conditions").trim();
        Map<String, String> tags = new HashMap<>();
        List<FilterConfig.FilterCondition> filterConditions = new ArrayList<>();
        Long startTime = null;
        Long endTime = null;

        String[] conditions = conditionsStr.split("\\s+AND\\s+");
        for (String condition : conditions) {
            condition = condition.trim();

            Matcher timeMatcher = TIME_RANGE_PATTERN.matcher(condition);
            if (timeMatcher.find() && condition.toLowerCase().startsWith("time")) {
                String op = timeMatcher.group(1);
                String value = timeMatcher.group(2);
                long timeValue = parseTimeValue(value);

                if (">=".equals(op) || ">".equals(op) || "==".equals(op) || "=".equals(op)) {
                    startTime = timeValue;
                }
                if ("<=".equals(op) || "<".equals(op) || "==".equals(op) || "=".equals(op)) {
                    endTime = timeValue;
                }
                continue;
            }

            Matcher tagMatcher = TAG_CONDITION_PATTERN.matcher(condition);
            if (tagMatcher.find()) {
                String field = tagMatcher.group(1);
                String op = tagMatcher.group(2);
                String value = tagMatcher.group(3);

                if ("=".equals(op) || "==".equals(op)) {
                    tags.put(field, value);
                } else {
                    FilterConfig.ComparisonOperator operator = mapOperator(op);
                    filterConditions.add(
                            new FilterConfig.FilterCondition(field, operator, value)
                    );
                }
            }
        }

        if (startTime != null || endTime != null) {
            TimeRange timeRange = new TimeRange();
            if (startTime != null) {
                timeRange.setStartTime(startTime);
            }
            if (endTime != null) {
                timeRange.setEndTime(endTime);
            }
            request.setTimeRange(timeRange);
        }

        if (!tags.isEmpty()) {
            request.setTags(tags);
        }

        if (!filterConditions.isEmpty()) {
            FilterConfig filterConfig = new FilterConfig(filterConditions);
            request.setFilter(filterConfig);
        }
    }

    private void parseGroupByClause(String query, QueryRequest request) {
        Matcher matcher = GROUP_BY_TIME_PATTERN.matcher(query);
        if (matcher.find()) {
            String interval = matcher.group(1);
            DownsamplingConfig downsampling = new DownsamplingConfig();
            downsampling.setInterval(interval);
            if (request.getAggregation() != null) {
                downsampling.setAggregationFunction(request.getAggregation().getFunctionName());
            }
            request.setDownsampling(downsampling);
        }
    }

    private void parseOrderByClause(String query, QueryRequest request) {
        Matcher matcher = ORDER_PATTERN.matcher(query);
        if (matcher.find()) {
            String orderBy = matcher.group(1);
            String direction = matcher.group(2);
            PaginationConfig pagination = request.getPagination();
            if (pagination == null) {
                pagination = new PaginationConfig();
                request.setPagination(pagination);
            }
            pagination.setOrderBy(orderBy);
            pagination.setDescending("DESC".equalsIgnoreCase(direction));
        }
    }

    private void parseLimitClause(String query, QueryRequest request) {
        Matcher matcher = LIMIT_PATTERN.matcher(query);
        if (matcher.find()) {
            int limit = Integer.parseInt(matcher.group(1));
            PaginationConfig pagination = request.getPagination();
            if (pagination == null) {
                pagination = new PaginationConfig();
                request.setPagination(pagination);
            }
            pagination.setLimit(limit);
        }
    }

    private void parseOffsetClause(String query, QueryRequest request) {
        Matcher matcher = OFFSET_PATTERN.matcher(query);
        if (matcher.find()) {
            int offset = Integer.parseInt(matcher.group(1));
            PaginationConfig pagination = request.getPagination();
            if (pagination == null) {
                pagination = new PaginationConfig();
                request.setPagination(pagination);
            }
            pagination.setOffset(offset);
        }
    }

    private void parseSourceClause(String query, QueryRequest request) {
        Matcher matcher = SOURCE_PATTERN.matcher(query);
        if (matcher.find()) {
            String sourcesStr = matcher.group(1).trim();
            String[] sources = sourcesStr.split("\\s*,\\s*");
            List<DataSourceType> dataSources = new ArrayList<>();
            for (String source : sources) {
                source = source.trim();
                try {
                    dataSources.add(DataSourceType.fromCode(source));
                } catch (IllegalArgumentException e) {
                    throw new QueryParseException("Unknown data source: " + source);
                }
            }
            if (!dataSources.isEmpty()) {
                request.setDataSources(dataSources);
            }
        }
    }

    private void parseCacheClause(String query, QueryRequest request) {
        Matcher matcher = CACHE_PATTERN.matcher(query);
        if (matcher.find()) {
            String value = matcher.group(1);
            if ("TRUE".equalsIgnoreCase(value)) {
                request.setUseCache(true);
            } else if ("FALSE".equalsIgnoreCase(value)) {
                request.setUseCache(false);
            } else {
                try {
                    int timeout = Integer.parseInt(value);
                    request.setUseCache(true);
                    request.setCacheTimeoutSeconds(timeout);
                } catch (NumberFormatException e) {
                    throw new QueryParseException("Invalid cache value: " + value);
                }
            }
        }
    }

    private long parseTimeValue(String value) {
        Matcher nowMatcher = TIME_NOW_PATTERN.matcher(value);
        if (nowMatcher.find()) {
            String duration = nowMatcher.group(1);
            long durationMs = parseDurationMs(duration);
            return System.currentTimeMillis() - durationMs;
        }

        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            try {
                return java.time.Instant.parse(value).toEpochMilli();
            } catch (Exception ex) {
                throw new QueryParseException("Invalid time value: " + value);
            }
        }
    }

    private long parseDurationMs(String duration) {
        long value = Long.parseLong(duration.replaceAll("[^0-9]", ""));
        if (duration.endsWith("ms")) return value;
        if (duration.endsWith("s")) return value * 1000;
        if (duration.endsWith("m")) return value * 60 * 1000;
        if (duration.endsWith("h")) return value * 3600 * 1000;
        if (duration.endsWith("d")) return value * 86400 * 1000;
        if (duration.endsWith("w")) return value * 7 * 86400 * 1000;
        return value;
    }

    private FilterConfig.ComparisonOperator mapOperator(String op) {
        switch (op) {
            case "!=":
                return FilterConfig.ComparisonOperator.NEQ;
            case ">":
                return FilterConfig.ComparisonOperator.GT;
            case ">=":
                return FilterConfig.ComparisonOperator.GTE;
            case "<":
                return FilterConfig.ComparisonOperator.LT;
            case "<=":
                return FilterConfig.ComparisonOperator.LTE;
            case "=~":
                return FilterConfig.ComparisonOperator.REGEX;
            case "!~":
                return FilterConfig.ComparisonOperator.NOT_REGEX;
            default:
                return FilterConfig.ComparisonOperator.EQ;
        }
    }
}
