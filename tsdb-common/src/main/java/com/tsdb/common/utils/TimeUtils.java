package com.tsdb.common.utils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class TimeUtils {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_DATE_TIME;

    public static String formatTimestamp(long timestamp) {
        return Instant.ofEpochMilli(timestamp).toString();
    }

    public static String formatTimestamp(long timestamp, String pattern) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern);
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault()).format(formatter);
    }

    public static long currentTimeMs() {
        return System.currentTimeMillis();
    }

    public static long currentTimeSec() {
        return System.currentTimeMillis() / 1000;
    }

    public static long parseToMs(String timeStr) {
        if (timeStr == null || timeStr.isEmpty()) {
            return currentTimeMs();
        }
        try {
            return Instant.parse(timeStr).toEpochMilli();
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid time format: " + timeStr, e);
        }
    }

    public static long alignToInterval(long timestamp, long intervalMs) {
        return (timestamp / intervalMs) * intervalMs;
    }

    public static long parseDurationMs(String duration) {
        if (duration == null || duration.isEmpty()) {
            return 0;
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

    public static String formatDuration(long durationMs) {
        if (durationMs >= 86400000 && durationMs % 86400000 == 0) {
            return (durationMs / 86400000) + "d";
        }
        if (durationMs >= 3600000 && durationMs % 3600000 == 0) {
            return (durationMs / 3600000) + "h";
        }
        if (durationMs >= 60000 && durationMs % 60000 == 0) {
            return (durationMs / 60000) + "m";
        }
        if (durationMs >= 1000 && durationMs % 1000 == 0) {
            return (durationMs / 1000) + "s";
        }
        return durationMs + "ms";
    }
}
