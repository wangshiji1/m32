package com.tsdb.common.audit;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class SlowQueryRecord {

    private String queryId;
    private String metric;
    private String querySql;
    private long startTime;
    private long endTime;
    private long executionTimeMs;
    private int resultCount;
    private String sourceTypes;
    private String username;
    private String clientIp;
    private Map<String, Object> metadata;
    private AtomicLong hitCount;
    private long lastHitTime;
    private long totalExecutionTime;

    public SlowQueryRecord() {
        this.metadata = new HashMap<>();
        this.hitCount = new AtomicLong(1);
        this.lastHitTime = System.currentTimeMillis();
    }

    public SlowQueryRecord(String queryId, String metric, String querySql, long executionTimeMs) {
        this.queryId = queryId;
        this.metric = metric;
        this.querySql = querySql;
        this.executionTimeMs = executionTimeMs;
        this.metadata = new HashMap<>();
        this.hitCount = new AtomicLong(1);
        this.lastHitTime = System.currentTimeMillis();
        this.totalExecutionTime = executionTimeMs;
    }

    public void incrementHit() {
        hitCount.incrementAndGet();
        lastHitTime = System.currentTimeMillis();
    }

    public void addExecutionTime(long timeMs) {
        totalExecutionTime += timeMs;
    }

    public long getAverageExecutionTime() {
        return totalExecutionTime / hitCount.get();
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

    public String getQuerySql() {
        return querySql;
    }

    public void setQuerySql(String querySql) {
        this.querySql = querySql;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public void setEndTime(long endTime) {
        this.endTime = endTime;
    }

    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    public void setExecutionTimeMs(long executionTimeMs) {
        this.executionTimeMs = executionTimeMs;
    }

    public int getResultCount() {
        return resultCount;
    }

    public void setResultCount(int resultCount) {
        this.resultCount = resultCount;
    }

    public String getSourceTypes() {
        return sourceTypes;
    }

    public void setSourceTypes(String sourceTypes) {
        this.sourceTypes = sourceTypes;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getClientIp() {
        return clientIp;
    }

    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }

    public void addMetadata(String key, Object value) {
        this.metadata.put(key, value);
    }

    public long getHitCount() {
        return hitCount.get();
    }

    public long getLastHitTime() {
        return lastHitTime;
    }

    public long getTotalExecutionTime() {
        return totalExecutionTime;
    }

    public void setTotalExecutionTime(long totalExecutionTime) {
        this.totalExecutionTime = totalExecutionTime;
    }

    public String getQuerySignature() {
        return metric + "|" + normalizeQuery(querySql);
    }

    private String normalizeQuery(String sql) {
        if (sql == null) {
            return "";
        }
        return sql.replaceAll("'[^']*'", "'?")
                  .replaceAll("\\d+", "?")
                  .replaceAll("\\s+", " ")
                  .trim();
    }
}
