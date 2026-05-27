package com.tsdb.common.model;

import com.tsdb.common.enums.DataSourceType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UnifiedQueryResult {

    private String queryId;
    private String metricName;
    private List<TimeSeriesPoint> mergedPoints;
    private List<String> sourceTypes;
    private Map<String, String> metadata;
    private long totalExecutionTimeMs;
    private boolean partialSuccess;
    private List<String> errors;

    public UnifiedQueryResult() {
        this.mergedPoints = new ArrayList<>();
        this.sourceTypes = new ArrayList<>();
        this.metadata = new HashMap<>();
        this.errors = new ArrayList<>();
    }

    public String getQueryId() {
        return queryId;
    }

    public void setQueryId(String queryId) {
        this.queryId = queryId;
    }

    public String getMetricName() {
        return metricName;
    }

    public void setMetricName(String metricName) {
        this.metricName = metricName;
    }

    public List<TimeSeriesPoint> getMergedPoints() {
        return mergedPoints;
    }

    public void setMergedPoints(List<TimeSeriesPoint> mergedPoints) {
        this.mergedPoints = mergedPoints;
    }

    public List<String> getSourceTypes() {
        return sourceTypes;
    }

    public void setSourceTypes(List<String> sourceTypes) {
        this.sourceTypes = sourceTypes;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }

    public long getTotalExecutionTimeMs() {
        return totalExecutionTimeMs;
    }

    public void setTotalExecutionTimeMs(long totalExecutionTimeMs) {
        this.totalExecutionTimeMs = totalExecutionTimeMs;
    }

    public boolean isPartialSuccess() {
        return partialSuccess;
    }

    public void setPartialSuccess(boolean partialSuccess) {
        this.partialSuccess = partialSuccess;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors;
    }

    public void addError(String error) {
        this.errors.add(error);
        this.partialSuccess = true;
    }
}
