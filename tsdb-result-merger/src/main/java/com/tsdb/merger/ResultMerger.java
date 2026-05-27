package com.tsdb.merger;

import com.tsdb.common.dto.DownsamplingConfig;
import com.tsdb.common.dto.PaginationConfig;
import com.tsdb.common.enums.AggregationType;
import com.tsdb.common.model.QueryResult;
import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.common.model.UnifiedQueryResult;
import com.tsdb.common.utils.TimeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

public class ResultMerger {

    private static final Logger logger = LoggerFactory.getLogger(ResultMerger.class);

    public UnifiedQueryResult merge(List<QueryResult> results) {
        return merge(results, null, null, null);
    }

    public UnifiedQueryResult merge(List<QueryResult> results,
                                     AggregationType aggregation,
                                     DownsamplingConfig downsampling,
                                     PaginationConfig pagination) {
        UnifiedQueryResult merged = new UnifiedQueryResult();

        if (results == null || results.isEmpty()) {
            return merged;
        }

        QueryResult first = results.get(0);
        merged.setQueryId(first.getQueryId());
        merged.setMetricName(first.getMetricName());

        Set<String> sourceTypes = new LinkedHashSet<>();
        List<TimeSeriesPoint> allPoints = new ArrayList<>();
        long totalTime = 0;
        List<String> errors = new ArrayList<>();

        for (QueryResult result : results) {
            if (result.getSourceType() != null) {
                sourceTypes.add(result.getSourceType().getCode());
            }
            totalTime += result.getExecutionTimeMs();

            if (result.getPoints() != null) {
                allPoints.addAll(result.getPoints());
            }

            if (result.getMetadata() != null && result.getMetadata().containsKey("error")) {
                errors.add(result.getMetadata().get("error"));
            }
        }

        merged.setSourceTypes(new ArrayList<>(sourceTypes));
        merged.setTotalExecutionTimeMs(totalTime);

        if (!errors.isEmpty()) {
            for (String error : errors) {
                merged.addError(error);
            }
        }

        sortPointsByTimestamp(allPoints);

        if (downsampling != null) {
            allPoints = applyDownsampling(allPoints, downsampling, aggregation);
        } else if (aggregation != null) {
            allPoints = applyAggregation(allPoints, aggregation);
        }

        sortPointsByTimestamp(allPoints);

        if (pagination != null) {
            allPoints = applyPagination(allPoints, pagination);
        }

        merged.setMergedPoints(allPoints);

        Map<String, String> metadata = new HashMap<>();
        metadata.put("totalSources", String.valueOf(sourceTypes.size()));
        metadata.put("totalPoints", String.valueOf(allPoints.size()));
        merged.setMetadata(metadata);

        return merged;
    }

    private void sortPointsByTimestamp(List<TimeSeriesPoint> points) {
        if (points == null || points.size() <= 1) {
            return;
        }
        points.sort((p1, p2) -> {
            Long t1 = p1.getTimestamp();
            Long t2 = p2.getTimestamp();
            if (t1 == null && t2 == null) return 0;
            if (t1 == null) return 1;
            if (t2 == null) return -1;
            return Long.compare(t1, t2);
        });
    }

    public List<TimeSeriesPoint> applyAggregation(List<TimeSeriesPoint> points, AggregationType aggregation) {
        if (points == null || points.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Long, List<TimeSeriesPoint>> groupedByTime = points.stream()
                .filter(p -> p.getTimestamp() != null)
                .collect(Collectors.groupingBy(
                        TimeSeriesPoint::getTimestamp,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<TimeSeriesPoint> result = new ArrayList<>();

        for (Map.Entry<Long, List<TimeSeriesPoint>> entry : groupedByTime.entrySet()) {
            Long timestamp = entry.getKey();
            List<TimeSeriesPoint> group = entry.getValue();

            Map<String, Object> aggregatedValues = aggregateValues(group, aggregation);

            TimeSeriesPoint point = new TimeSeriesPoint();
            point.setTimestamp(timestamp);
            point.setValues(aggregatedValues);
            point.setTags(group.get(0).getTags());

            result.add(point);
        }

        return result;
    }

    public List<TimeSeriesPoint> applyDownsampling(List<TimeSeriesPoint> points,
                                                    DownsamplingConfig downsampling,
                                                    AggregationType aggregation) {
        if (points == null || points.isEmpty()) {
            return new ArrayList<>();
        }

        long intervalMs = downsampling.getIntervalMs();
        if (intervalMs <= 0) {
            return points;
        }

        long minTime = points.stream()
                .map(TimeSeriesPoint::getTimestamp)
                .filter(Objects::nonNull)
                .min(Long::compareTo)
                .orElse(0L);

        long maxTime = points.stream()
                .map(TimeSeriesPoint::getTimestamp)
                .filter(Objects::nonNull)
                .max(Long::compareTo)
                .orElse(System.currentTimeMillis());

        long alignedMin = TimeUtils.alignToInterval(minTime, intervalMs);
        long alignedMax = TimeUtils.alignToInterval(maxTime, intervalMs) + intervalMs;

        Map<Long, List<TimeSeriesPoint>> buckets = new LinkedHashMap<>();
        for (long bucket = alignedMin; bucket < alignedMax; bucket += intervalMs) {
            buckets.put(bucket, new ArrayList<>());
        }

        for (TimeSeriesPoint point : points) {
            if (point.getTimestamp() == null) {
                continue;
            }
            long bucketStart = TimeUtils.alignToInterval(point.getTimestamp(), intervalMs);
            buckets.computeIfAbsent(bucketStart, k -> new ArrayList<>()).add(point);
        }

        AggregationType aggFunc = aggregation != null ? aggregation : AggregationType.AVG;

        List<TimeSeriesPoint> result = new ArrayList<>();
        for (Map.Entry<Long, List<TimeSeriesPoint>> entry : buckets.entrySet()) {
            Long bucketTime = entry.getKey();
            List<TimeSeriesPoint> bucketPoints = entry.getValue();

            TimeSeriesPoint point = new TimeSeriesPoint();
            point.setTimestamp(bucketTime);

            if (bucketPoints.isEmpty()) {
                if (downsampling.isFill()) {
                    Map<String, Object> values = new HashMap<>();
                    values.put("value", parseFillValue(downsampling.getFillValue()));
                    point.setValues(values);
                } else {
                    continue;
                }
            } else {
                Map<String, Object> aggregatedValues = aggregateValues(bucketPoints, aggFunc);
                point.setValues(aggregatedValues);

                if (!bucketPoints.isEmpty()) {
                    point.setTags(bucketPoints.get(0).getTags());
                }
            }

            result.add(point);
        }

        return result;
    }

    private Map<String, Object> aggregateValues(List<TimeSeriesPoint> points, AggregationType aggregation) {
        Map<String, Object> result = new HashMap<>();

        Set<String> fields = points.stream()
                .filter(p -> p.getValues() != null)
                .flatMap(p -> p.getValues().keySet().stream())
                .collect(Collectors.toSet());

        for (String field : fields) {
            List<Double> values = points.stream()
                    .map(p -> p.getValue(field))
                    .filter(v -> v instanceof Number)
                    .map(v -> ((Number) v).doubleValue())
                    .toList();

            if (values.isEmpty()) {
                continue;
            }

            double aggregated = switch (aggregation) {
                case COUNT -> values.size();
                case SUM -> values.stream().mapToDouble(Double::doubleValue).sum();
                case AVG -> values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                case MIN -> values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
                case MAX -> values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
                case FIRST -> values.get(0);
                case LAST -> values.get(values.size() - 1);
                case MEDIAN -> calculateMedian(values);
                default -> values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            };

            result.put(field, aggregated);
        }

        return result;
    }

    private double calculateMedian(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int size = sorted.size();
        if (size % 2 == 0) {
            return (sorted.get(size / 2 - 1) + sorted.get(size / 2)) / 2.0;
        } else {
            return sorted.get(size / 2);
        }
    }

    private Object parseFillValue(String fillValue) {
        if (fillValue == null) {
            return 0;
        }
        if ("null".equalsIgnoreCase(fillValue)) {
            return null;
        }
        try {
            return Double.parseDouble(fillValue);
        } catch (NumberFormatException e) {
            return fillValue;
        }
    }

    public List<TimeSeriesPoint> applyPagination(List<TimeSeriesPoint> points, PaginationConfig pagination) {
        if (points == null || points.isEmpty()) {
            return new ArrayList<>();
        }

        int offset = pagination.getOffset();
        int limit = pagination.getLimit();

        if (offset < 0) {
            offset = 0;
        }
        if (limit <= 0) {
            limit = 1000;
        }

        if (pagination.getOrderBy() != null) {
            final String orderBy = pagination.getOrderBy();
            final boolean descending = pagination.isDescending();

            points.sort((p1, p2) -> {
                Object v1 = p1.getValue(orderBy);
                Object v2 = p2.getValue(orderBy);

                if (v1 == null && v2 == null) return 0;
                if (v1 == null) return descending ? 1 : -1;
                if (v2 == null) return descending ? -1 : 1;

                if (v1 instanceof Number && v2 instanceof Number) {
                    int cmp = Double.compare(((Number) v1).doubleValue(), ((Number) v2).doubleValue());
                    return descending ? -cmp : cmp;
                }

                int cmp = v1.toString().compareTo(v2.toString());
                return descending ? -cmp : cmp;
            });
        }

        if (offset >= points.size()) {
            return new ArrayList<>();
        }

        int end = Math.min(offset + limit, points.size());
        return new ArrayList<>(points.subList(offset, end));
    }

    public Map<String, Object> getStatistics(List<TimeSeriesPoint> points) {
        Map<String, Object> stats = new HashMap<>();

        if (points == null || points.isEmpty()) {
            stats.put("count", 0);
            return stats;
        }

        stats.put("count", points.size());

        Long minTime = points.stream()
                .map(TimeSeriesPoint::getTimestamp)
                .filter(Objects::nonNull)
                .min(Long::compareTo)
                .orElse(null);
        Long maxTime = points.stream()
                .map(TimeSeriesPoint::getTimestamp)
                .filter(Objects::nonNull)
                .max(Long::compareTo)
                .orElse(null);

        if (minTime != null) {
            stats.put("startTime", minTime);
            stats.put("startTimeFormatted", TimeUtils.formatTimestamp(minTime));
        }
        if (maxTime != null) {
            stats.put("endTime", maxTime);
            stats.put("endTimeFormatted", TimeUtils.formatTimestamp(maxTime));
        }
        if (minTime != null && maxTime != null) {
            stats.put("durationMs", maxTime - minTime);
        }

        Set<String> tags = points.stream()
                .filter(p -> p.getTags() != null)
                .flatMap(p -> p.getTags().keySet().stream())
                .collect(Collectors.toSet());
        stats.put("uniqueTags", tags);

        Set<String> fields = points.stream()
                .filter(p -> p.getValues() != null)
                .flatMap(p -> p.getValues().keySet().stream())
                .collect(Collectors.toSet());
        stats.put("uniqueFields", fields);

        return stats;
    }
}
