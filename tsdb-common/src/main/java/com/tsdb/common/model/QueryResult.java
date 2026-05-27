package com.tsdb.common.model;

import com.tsdb.common.enums.DataSourceType;

import java.util.List;
import java.util.Map;

public class QueryResult {

    private String queryId;
    private DataSourceType sourceType;
    private String metricName;
    private List<TimeSeriesPoint> points;
    private Map<String, String> metadata;
    private long executionTimeMs;
    private boolean fromCache;

    public QueryResult() {
    }

    public QueryResult(String queryId, DataSourceType sourceType, String metricName, List<TimeSeriesPoint> points) {
        this.queryId = queryId;
        this.sourceType = sourceType;
        this.metricName = metricName;
        this.points = points;
    }

    public String getQueryId() {
        return queryId;
    }

    public void setQueryId(String queryId) {
        this.queryId = queryId;
    }

    public DataSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(DataSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getMetricName() {
        return metricName;
    }

    public void setMetricName(String metricName) {
        this.metricName = metricName;
    }

    public List<TimeSeriesPoint> getPoints() {
        return points;
    }

    public void setPoints(List<TimeSeriesPoint> points) {
        this.points = points;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    public boolean isFromCache() {
        return fromCache;
    }

    public void setFromCache(boolean fromCache) {
        this.fromCache = fromCache;
    }
}
