package com.tsdb.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class SlowQueryLogger {

    private static final Logger logger = LoggerFactory.getLogger(SlowQueryLogger.class);

    private static final long DEFAULT_SLOW_QUERY_THRESHOLD_MS = 5000;
    private static final int DEFAULT_MAX_RECORDS = 10000;
    private static final int DEFAULT_TOP_N = 20;

    private final Map<String, SlowQueryRecord> slowQueries;
    private final Map<String, SlowQueryRecord> querySignatures;
    private final AtomicLong totalQueries;
    private final AtomicLong totalSlowQueries;
    private final AtomicLong totalExecutionTime;

    private long slowQueryThresholdMs;
    private int maxRecords;
    private int topN;
    private boolean enabled;

    public SlowQueryLogger() {
        this(DEFAULT_SLOW_QUERY_THRESHOLD_MS, DEFAULT_MAX_RECORDS, DEFAULT_TOP_N);
    }

    public SlowQueryLogger(long slowQueryThresholdMs, int maxRecords, int topN) {
        this.slowQueries = Collections.synchronizedMap(new LinkedHashMap<String, SlowQueryRecord>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, SlowQueryRecord> eldest) {
                return size() > maxRecords;
            }
        });
        this.querySignatures = new ConcurrentHashMap<>();
        this.totalQueries = new AtomicLong(0);
        this.totalSlowQueries = new AtomicLong(0);
        this.totalExecutionTime = new AtomicLong(0);
        this.slowQueryThresholdMs = slowQueryThresholdMs;
        this.maxRecords = maxRecords;
        this.topN = topN;
        this.enabled = true;
    }

    public void recordQuery(SlowQueryRecord record) {
        if (!enabled) {
            return;
        }

        totalQueries.incrementAndGet();
        totalExecutionTime.addAndGet(record.getExecutionTimeMs());

        if (record.getExecutionTimeMs() >= slowQueryThresholdMs) {
            totalSlowQueries.incrementAndGet();
            slowQueries.put(record.getQueryId(), record);
            logger.warn("Slow query detected: {}ms, metric={}, queryId={}",
                    record.getExecutionTimeMs(), record.getMetric(), record.getQueryId());

            String signature = record.getQuerySignature();
            QuerySignatureStats stats = getOrCreateSignatureStats(signature);
            stats.recordSlowQuery(record);
        }
    }

    public boolean isSlowQuery(long executionTimeMs) {
        return executionTimeMs >= slowQueryThresholdMs;
    }

    public List<SlowQueryRecord> getRecentSlowQueries(int limit) {
        List<SlowQueryRecord> records = new ArrayList<>(slowQueries.values());
        records.sort((a, b) -> Long.compare(b.getEndTime(), a.getEndTime()));
        return records.subList(0, Math.min(limit, records.size()));
    }

    public List<SlowQueryRecord> getTopSlowQueries(int limit) {
        List<SlowQueryRecord> records = new ArrayList<>(slowQueries.values());
        records.sort((a, b) -> Long.compare(b.getExecutionTimeMs(), a.getExecutionTimeMs()));
        return records.subList(0, Math.min(limit, records.size()));
    }

    public List<QuerySignatureStats> getTopSlowQuerySignatures(int limit) {
        List<QuerySignatureStats> stats = new ArrayList<>(signatureStatsMap.values());
        stats.sort((a, b) -> Long.compare(b.getTotalExecutionTime(), a.getTotalExecutionTime()));
        return stats.subList(0, Math.min(limit, stats.size()));
    }

    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("enabled", enabled);
        stats.put("slowQueryThresholdMs", slowQueryThresholdMs);
        stats.put("totalQueries", totalQueries.get());
        stats.put("totalSlowQueries", totalSlowQueries.get());
        stats.put("totalExecutionTimeMs", totalExecutionTime.get());
        stats.put("currentSlowQueryCount", slowQueries.size());
        stats.put("uniqueSlowQueryPatterns", signatureStatsMap.size());

        long total = totalQueries.get();
        if (total > 0) {
            stats.put("slowQueryRate", String.format("%.2f%%", (totalSlowQueries.get() * 100.0) / total));
            stats.put("averageExecutionTimeMs", totalExecutionTime.get() / total);
        }

        return stats;
    }

    public SlowQueryReport generateReport() {
        SlowQueryReport report = new SlowQueryReport();
        report.setReportTime(System.currentTimeMillis());
        report.setStatistics(getStatistics());
        report.setRecentSlowQueries(getRecentSlowQueries(topN));
        report.setTopSlowQueries(getTopSlowQueries(topN));
        report.setTopSlowPatterns(getTopSlowQuerySignatures(topN));
        return report;
    }

    public void clear() {
        slowQueries.clear();
        signatureStatsMap.clear();
        totalQueries.set(0);
        totalSlowQueries.set(0);
        totalExecutionTime.set(0);
        logger.info("Slow query logs cleared");
    }

    public long getSlowQueryThresholdMs() {
        return slowQueryThresholdMs;
    }

    public void setSlowQueryThresholdMs(long slowQueryThresholdMs) {
        this.slowQueryThresholdMs = slowQueryThresholdMs;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    private final Map<String, QuerySignatureStats> signatureStatsMap = new ConcurrentHashMap<>();

    private QuerySignatureStats getOrCreateSignatureStats(String signature) {
        return signatureStatsMap.computeIfAbsent(signature, k -> new QuerySignatureStats(signature));
    }

    public static class QuerySignatureStats {
        private final String signature;
        private final AtomicLong count;
        private final AtomicLong totalExecutionTime;
        private final AtomicLong maxExecutionTime;
        private final AtomicLong minExecutionTime;
        private volatile long lastSeenTime;
        private volatile String sampleQuery;
        private volatile String sampleMetric;

        public QuerySignatureStats(String signature) {
            this.signature = signature;
            this.count = new AtomicLong(0);
            this.totalExecutionTime = new AtomicLong(0);
            this.maxExecutionTime = new AtomicLong(0);
            this.minExecutionTime = new AtomicLong(Long.MAX_VALUE);
        }

        public void recordSlowQuery(SlowQueryRecord record) {
            count.incrementAndGet();
            long time = record.getExecutionTimeMs();
            totalExecutionTime.addAndGet(time);
            updateMax(time);
            updateMin(time);
            lastSeenTime = System.currentTimeMillis();
            if (sampleQuery == null) {
                sampleQuery = record.getQuerySql();
                sampleMetric = record.getMetric();
            }
        }

        private void updateMax(long value) {
            long current = maxExecutionTime.get();
            while (value > current) {
                if (maxExecutionTime.compareAndSet(current, value)) {
                    break;
                }
                current = maxExecutionTime.get();
            }
        }

        private void updateMin(long value) {
            long current = minExecutionTime.get();
            while (value < current) {
                if (minExecutionTime.compareAndSet(current, value)) {
                    break;
                }
                current = minExecutionTime.get();
            }
        }

        public String getSignature() { return signature; }
        public long getCount() { return count.get(); }
        public long getTotalExecutionTime() { return totalExecutionTime.get(); }
        public long getMaxExecutionTime() { return maxExecutionTime.get(); }
        public long getMinExecutionTime() { return minExecutionTime.get(); }
        public long getAverageExecutionTime() { return totalExecutionTime.get() / Math.max(1, count.get()); }
        public long getLastSeenTime() { return lastSeenTime; }
        public String getSampleQuery() { return sampleQuery; }
        public String getSampleMetric() { return sampleMetric; }
    }
}
