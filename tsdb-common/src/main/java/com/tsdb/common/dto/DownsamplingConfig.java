package com.tsdb.common.dto;

public class DownsamplingConfig {

    private String interval;
    private String aggregationFunction;
    private boolean fill;
    private String fillValue;

    public DownsamplingConfig() {
    }

    public DownsamplingConfig(String interval, String aggregationFunction) {
        this.interval = interval;
        this.aggregationFunction = aggregationFunction;
        this.fill = false;
    }

    public static DownsamplingConfig of(String interval, String function) {
        return new DownsamplingConfig(interval, function);
    }

    public String getInterval() {
        return interval;
    }

    public void setInterval(String interval) {
        this.interval = interval;
    }

    public String getAggregationFunction() {
        return aggregationFunction;
    }

    public void setAggregationFunction(String aggregationFunction) {
        this.aggregationFunction = aggregationFunction;
    }

    public boolean isFill() {
        return fill;
    }

    public void setFill(boolean fill) {
        this.fill = fill;
    }

    public String getFillValue() {
        return fillValue;
    }

    public void setFillValue(String fillValue) {
        this.fillValue = fillValue;
    }

    public long getIntervalMs() {
        if (interval == null) {
            return 0;
        }
        long value = Long.parseLong(interval.replaceAll("[^0-9]", ""));
        if (interval.endsWith("ms")) return value;
        if (interval.endsWith("s")) return value * 1000;
        if (interval.endsWith("m")) return value * 60 * 1000;
        if (interval.endsWith("h")) return value * 3600 * 1000;
        if (interval.endsWith("d")) return value * 86400 * 1000;
        return value;
    }
}
