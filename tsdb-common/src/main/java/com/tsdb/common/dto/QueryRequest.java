package com.tsdb.common.dto;

import com.tsdb.common.enums.AggregationType;
import com.tsdb.common.enums.DataSourceType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class QueryRequest {

    private String queryId;
    private String metric;
    private List<DataSourceType> dataSources;
    private TimeRange timeRange;
    private List<String> fields;
    private Map<String, String> tags;
    private AggregationType aggregation;
    private String aggregationField;
    private DownsamplingConfig downsampling;
    private PaginationConfig pagination;
    private FilterConfig filter;
    private boolean useCache;
    private int cacheTimeoutSeconds;

    public QueryRequest() {
        this.dataSources = new ArrayList<>();
        this.fields = new ArrayList<>();
        this.tags = new HashMap<>();
        this.useCache = true;
        this.cacheTimeoutSeconds = 300;
    }

    public String getQueryId() {
        return queryId;
    }

    public void setQueryId(String queryId) {
        this.queryId = queryId;
    }

    public String getMetric() {
        return metric;
    }

    public void setMetric(String metric) {
        this.metric = metric;
    }

    public List<DataSourceType> getDataSources() {
        return dataSources;
    }

    public void setDataSources(List<DataSourceType> dataSources) {
        this.dataSources = dataSources;
    }

    public TimeRange getTimeRange() {
        return timeRange;
    }

    public void setTimeRange(TimeRange timeRange) {
        this.timeRange = timeRange;
    }

    public List<String> getFields() {
        return fields;
    }

    public void setFields(List<String> fields) {
        this.fields = fields;
    }

    public Map<String, String> getTags() {
        return tags;
    }

    public void setTags(Map<String, String> tags) {
        this.tags = tags;
    }

    public AggregationType getAggregation() {
        return aggregation;
    }

    public void setAggregation(AggregationType aggregation) {
        this.aggregation = aggregation;
    }

    public String getAggregationField() {
        return aggregationField;
    }

    public void setAggregationField(String aggregationField) {
        this.aggregationField = aggregationField;
    }

    public DownsamplingConfig getDownsampling() {
        return downsampling;
    }

    public void setDownsampling(DownsamplingConfig downsampling) {
        this.downsampling = downsampling;
    }

    public PaginationConfig getPagination() {
        return pagination;
    }

    public void setPagination(PaginationConfig pagination) {
        this.pagination = pagination;
    }

    public FilterConfig getFilter() {
        return filter;
    }

    public void setFilter(FilterConfig filter) {
        this.filter = filter;
    }

    public boolean isUseCache() {
        return useCache;
    }

    public void setUseCache(boolean useCache) {
        this.useCache = useCache;
    }

    public int getCacheTimeoutSeconds() {
        return cacheTimeoutSeconds;
    }

    public void setCacheTimeoutSeconds(int cacheTimeoutSeconds) {
        this.cacheTimeoutSeconds = cacheTimeoutSeconds;
    }

    public String generateCacheKey() {
        StringBuilder key = new StringBuilder();
        key.append("query:");
        key.append(metric).append(":");
        if (timeRange != null) {
            key.append(timeRange.getStartTime()).append("-").append(timeRange.getEndTime()).append(":");
        }
        if (aggregation != null) {
            key.append(aggregation.name()).append(":");
        }
        if (aggregationField != null) {
            key.append(aggregationField).append(":");
        }
        if (downsampling != null) {
            key.append(downsampling.getInterval()).append(":");
        }
        if (!tags.isEmpty()) {
            key.append(tags.hashCode()).append(":");
        }
        if (dataSources != null && !dataSources.isEmpty()) {
            key.append(dataSources.hashCode());
        }
        return key.toString();
    }
}
