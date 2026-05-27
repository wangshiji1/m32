package com.tsdb.common.model;

import java.util.List;
import java.util.Map;

public class TimeSeriesPoint {

    private Long timestamp;
    private Map<String, Object> values;
    private Map<String, String> tags;

    public TimeSeriesPoint() {
    }

    public TimeSeriesPoint(Long timestamp, Map<String, Object> values, Map<String, String> tags) {
        this.timestamp = timestamp;
        this.values = values;
        this.tags = tags;
    }

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public void setValues(Map<String, Object> values) {
        this.values = values;
    }

    public Map<String, String> getTags() {
        return tags;
    }

    public void setTags(Map<String, String> tags) {
        this.tags = tags;
    }

    public Object getValue(String field) {
        return values != null ? values.get(field) : null;
    }

    public void setValue(String field, Object value) {
        if (values != null) {
            values.put(field, value);
        }
    }
}
