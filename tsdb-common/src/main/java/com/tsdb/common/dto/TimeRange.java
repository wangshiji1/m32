package com.tsdb.common.dto;

public class TimeRange {

    private Long startTime;
    private Long endTime;
    private String relativeStart;
    private String relativeEnd;

    public TimeRange() {
    }

    public TimeRange(Long startTime, Long endTime) {
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public static TimeRange absolute(Long startTime, Long endTime) {
        return new TimeRange(startTime, endTime);
    }

    public static TimeRange relative(String relativeStart) {
        TimeRange range = new TimeRange();
        range.relativeStart = relativeStart;
        return range;
    }

    public static TimeRange last(String duration) {
        TimeRange range = new TimeRange();
        range.relativeStart = "-" + duration;
        return range;
    }

    public Long getStartTime() {
        return startTime;
    }

    public void setStartTime(Long startTime) {
        this.startTime = startTime;
    }

    public Long getEndTime() {
        return endTime;
    }

    public void setEndTime(Long endTime) {
        this.endTime = endTime;
    }

    public String getRelativeStart() {
        return relativeStart;
    }

    public void setRelativeStart(String relativeStart) {
        this.relativeStart = relativeStart;
    }

    public String getRelativeEnd() {
        return relativeEnd;
    }

    public void setRelativeEnd(String relativeEnd) {
        this.relativeEnd = relativeEnd;
    }

    public boolean isRelative() {
        return relativeStart != null || relativeEnd != null;
    }

    public long resolveStartTime() {
        if (startTime != null) {
            return startTime;
        }
        if (relativeStart != null) {
            return System.currentTimeMillis() - parseDuration(relativeStart);
        }
        return 0L;
    }

    public long resolveEndTime() {
        if (endTime != null) {
            return endTime;
        }
        if (relativeEnd != null) {
            return System.currentTimeMillis() - parseDuration(relativeEnd);
        }
        return System.currentTimeMillis();
    }

    private long parseDuration(String duration) {
        if (duration.startsWith("-")) {
            duration = duration.substring(1);
        }
        long value = Long.parseLong(duration.replaceAll("[^0-9]", ""));
        if (duration.endsWith("ms")) return value;
        if (duration.endsWith("s")) return value * 1000;
        if (duration.endsWith("m")) return value * 60 * 1000;
        if (duration.endsWith("h")) return value * 3600 * 1000;
        if (duration.endsWith("d")) return value * 86400 * 1000;
        if (duration.endsWith("w")) return value * 7 * 86400 * 1000;
        return value;
    }
}
