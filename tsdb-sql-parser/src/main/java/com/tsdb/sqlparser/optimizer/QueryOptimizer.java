package com.tsdb.sqlparser.optimizer;

import com.tsdb.common.dto.DownsamplingConfig;
import com.tsdb.common.dto.PaginationConfig;
import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.dto.TimeRange;
import com.tsdb.common.enums.AggregationType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class QueryOptimizer {

    private static final Logger logger = LoggerFactory.getLogger(QueryOptimizer.class);

    private static final long RECOMMENDED_MAX_POINTS = 5000;
    private static final long MIN_DOWNSAMPLE_INTERVAL_MS = 1000;
    private static final int MAX_LIMIT_WITHOUT_FILTER = 10000;

    private boolean enabled;
    private boolean autoDownsampling;
    private boolean smartLimit;
    private boolean pushDownPredicates;
    private long recommendedMaxPoints;

    public QueryOptimizer() {
        this.enabled = true;
        this.autoDownsampling = true;
        this.smartLimit = true;
        this.pushDownPredicates = true;
        this.recommendedMaxPoints = RECOMMENDED_MAX_POINTS;
    }

    public OptimizationResult optimize(QueryRequest request) {
        OptimizationResult result = new OptimizationResult();
        result.setOriginalRequest(request);

        if (!enabled) {
            result.setOptimizedRequest(request);
            result.setOptimized(false);
            return result;
        }

        QueryRequest optimized = copyRequest(request);
        List<String> optimizations = new ArrayList<>();

        optimizeTimeRange(optimized, optimizations);
        optimizeDownsampling(optimized, optimizations);
        optimizePagination(optimized, optimizations);
        optimizeAggregation(optimized, optimizations);
        optimizeSelectivity(optimized, optimizations);

        result.setOptimizedRequest(optimized);
        result.setOptimizations(optimizations);
        result.setOptimized(!optimizations.isEmpty());

        if (result.isOptimized()) {
            logger.debug("Query optimized: {}", String.join(", ", optimizations));
        }

        return result;
    }

    private void optimizeTimeRange(QueryRequest request, List<String> optimizations) {
        if (request.getTimeRange() == null) {
            long oneHourAgo = System.currentTimeMillis() - 3600000;
            TimeRange timeRange = new TimeRange();
            timeRange.setStartTime(oneHourAgo);
            timeRange.setEndTime(System.currentTimeMillis());
            request.setTimeRange(timeRange);
            optimizations.add("Added default time range (last 1 hour)");
        }

        if (request.getTimeRange() != null) {
            long start = request.getTimeRange().resolveStartTime();
            long end = request.getTimeRange().resolveEndTime();
            long duration = end - start;

            if (duration > 86400000 * 30) {
                optimizations.add("Large time range detected: " + (duration / 86400000) + " days");
            }
        }
    }

    private void optimizeDownsampling(QueryRequest request, List<String> optimizations) {
        if (!autoDownsampling) {
            return;
        }

        if (request.getTimeRange() == null) {
            return;
        }

        if (request.getDownsampling() != null) {
            return;
        }

        long start = request.getTimeRange().resolveStartTime();
        long end = request.getTimeRange().resolveEndTime();
        long durationMs = end - start;

        if (durationMs <= 0) {
            return;
        }

        long estimatedPoints = estimatePoints(request, durationMs);

        if (estimatedPoints > recommendedMaxPoints) {
            long optimalInterval = calculateOptimalInterval(durationMs, recommendedMaxPoints);
            optimalInterval = Math.max(optimalInterval, MIN_DOWNSAMPLE_INTERVAL_MS);

            String intervalStr = formatInterval(optimalInterval);
            DownsamplingConfig downsampling = new DownsamplingConfig();
            downsampling.setInterval(intervalStr);
            downsampling.setAggregationFunction(
                    request.getAggregation() != null ? request.getAggregation().getFunctionName() : "avg"
            );
            request.setDownsampling(downsampling);
            optimizations.add(String.format(
                    "Auto downsampling enabled: interval=%s, estimated points=%d -> %d",
                    intervalStr, estimatedPoints, durationMs / optimalInterval
            ));
        }
    }

    private void optimizePagination(QueryRequest request, List<String> optimizations) {
        if (!smartLimit) {
            return;
        }

        if (request.getPagination() == null || request.getPagination().getLimit() <= 0) {
            boolean hasFilter = request.getTags() != null && !request.getTags().isEmpty();
            int defaultLimit = hasFilter ? 50000 : MAX_LIMIT_WITHOUT_FILTER;

            PaginationConfig pagination = new PaginationConfig();
            pagination.setLimit(defaultLimit);
            request.setPagination(pagination);
            optimizations.add("Added default limit: " + defaultLimit);
        }

        if (request.getPagination() != null && request.getPagination().getLimit() > 100000) {
            optimizations.add("Large limit detected: " + request.getPagination().getLimit());
        }
    }

    private void optimizeAggregation(QueryRequest request, List<String> optimizations) {
        if (request.getAggregation() == null && request.getDownsampling() != null) {
            request.setAggregation(AggregationType.AVG);
            request.setAggregationField("value");
            optimizations.add("Default aggregation set to AVG(value)");
        }

        if (request.getAggregation() != null && request.getAggregationField() == null) {
            request.setAggregationField("value");
            optimizations.add("Default aggregation field set to 'value'");
        }
    }

    private void optimizeSelectivity(QueryRequest request, List<String> optimizations) {
        if (!pushDownPredicates) {
            return;
        }

        if (request.getTags() == null || request.getTags().isEmpty()) {
            optimizations.add("Warning: No tag filters, query may scan full dataset");
        }
    }

    private long estimatePoints(QueryRequest request, long durationMs) {
        long assumedIntervalMs = 1000;
        return durationMs / assumedIntervalMs;
    }

    private long calculateOptimalInterval(long durationMs, long targetPoints) {
        return durationMs / targetPoints;
    }

    private String formatInterval(long intervalMs) {
        if (intervalMs >= 86400000 && intervalMs % 86400000 == 0) {
            return (intervalMs / 86400000) + "d";
        }
        if (intervalMs >= 3600000 && intervalMs % 3600000 == 0) {
            return (intervalMs / 3600000) + "h";
        }
        if (intervalMs >= 60000 && intervalMs % 60000 == 0) {
            return (intervalMs / 60000) + "m";
        }
        if (intervalMs >= 1000 && intervalMs % 1000 == 0) {
            return (intervalMs / 1000) + "s";
        }
        return intervalMs + "ms";
    }

    private QueryRequest copyRequest(QueryRequest original) {
        QueryRequest copy = new QueryRequest();
        copy.setQueryId(original.getQueryId());
        copy.setMetric(original.getMetric());
        copy.setDataSources(original.getDataSources() != null ? new ArrayList<>(original.getDataSources()) : null);
        copy.setTimeRange(original.getTimeRange());
        copy.setFields(original.getFields() != null ? new ArrayList<>(original.getFields()) : null);
        copy.setTags(original.getTags() != null ? new java.util.HashMap<>(original.getTags()) : null);
        copy.setAggregation(original.getAggregation());
        copy.setAggregationField(original.getAggregationField());
        copy.setDownsampling(original.getDownsampling());
        copy.setPagination(original.getPagination());
        copy.setFilter(original.getFilter());
        copy.setUseCache(original.isUseCache());
        copy.setCacheTimeoutSeconds(original.getCacheTimeoutSeconds());
        return copy;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isAutoDownsampling() {
        return autoDownsampling;
    }

    public void setAutoDownsampling(boolean autoDownsampling) {
        this.autoDownsampling = autoDownsampling;
    }

    public boolean isSmartLimit() {
        return smartLimit;
    }

    public void setSmartLimit(boolean smartLimit) {
        this.smartLimit = smartLimit;
    }

    public boolean isPushDownPredicates() {
        return pushDownPredicates;
    }

    public void setPushDownPredicates(boolean pushDownPredicates) {
        this.pushDownPredicates = pushDownPredicates;
    }

    public long getRecommendedMaxPoints() {
        return recommendedMaxPoints;
    }

    public void setRecommendedMaxPoints(long recommendedMaxPoints) {
        this.recommendedMaxPoints = recommendedMaxPoints;
    }
}
