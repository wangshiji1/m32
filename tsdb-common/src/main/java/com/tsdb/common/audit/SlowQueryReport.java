package com.tsdb.common.audit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SlowQueryReport {

    private long reportTime;
    private Map<String, Object> statistics;
    private List<SlowQueryRecord> recentSlowQueries;
    private List<SlowQueryRecord> topSlowQueries;
    private List<SlowQueryLogger.QuerySignatureStats> topSlowPatterns;
    private List<String> recommendations;

    public SlowQueryReport() {
        this.statistics = new HashMap<>();
    }

    public long getReportTime() {
        return reportTime;
    }

    public void setReportTime(long reportTime) {
        this.reportTime = reportTime;
    }

    public Map<String, Object> getStatistics() {
        return statistics;
    }

    public void setStatistics(Map<String, Object> statistics) {
        this.statistics = statistics;
    }

    public List<SlowQueryRecord> getRecentSlowQueries() {
        return recentSlowQueries;
    }

    public void setRecentSlowQueries(List<SlowQueryRecord> recentSlowQueries) {
        this.recentSlowQueries = recentSlowQueries;
    }

    public List<SlowQueryRecord> getTopSlowQueries() {
        return topSlowQueries;
    }

    public void setTopSlowQueries(List<SlowQueryRecord> topSlowQueries) {
        this.topSlowQueries = topSlowQueries;
    }

    public List<SlowQueryLogger.QuerySignatureStats> getTopSlowPatterns() {
        return topSlowPatterns;
    }

    public void setTopSlowPatterns(List<SlowQueryLogger.QuerySignatureStats> topSlowPatterns) {
        this.topSlowPatterns = topSlowPatterns;
    }

    public List<String> getRecommendations() {
        return recommendations;
    }

    public void setRecommendations(List<String> recommendations) {
        this.recommendations = recommendations;
    }

    public String toFormattedString() {
        StringBuilder sb = new StringBuilder();
        sb.append("========================================\n");
        sb.append("      Slow Query Analysis Report\n");
        sb.append("========================================\n\n");

        sb.append("Statistics:\n");
        sb.append(repeatChar('-', 40)).append("\n");
        for (Map.Entry<String, Object> entry : statistics.entrySet()) {
            sb.append(String.format("%-25s: %s%n", entry.getKey(), entry.getValue()));
        }
        sb.append("\n");

        if (topSlowPatterns != null && !topSlowPatterns.isEmpty()) {
            sb.append("Top Slow Query Patterns:\n");
            sb.append(repeatChar('-', 40)).append("\n");
            int idx = 1;
            for (SlowQueryLogger.QuerySignatureStats pattern : topSlowPatterns) {
                sb.append(String.format("%d. Metric: %s%n", idx++, pattern.getSampleMetric()));
                sb.append(String.format("   Count: %d, Avg: %dms, Max: %dms%n",
                        pattern.getCount(),
                        pattern.getAverageExecutionTime(),
                        pattern.getMaxExecutionTime()));
                sb.append(String.format("   Sample: %s%n", truncate(pattern.getSampleQuery(), 100)));
                sb.append("\n");
            }
        }

        if (recommendations != null && !recommendations.isEmpty()) {
            sb.append("Optimization Recommendations:\n");
            sb.append(repeatChar('-', 40)).append("\n");
            for (String rec : recommendations) {
                sb.append("  * ").append(rec).append("\n");
            }
        }

        return sb.toString();
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }

    private String repeatChar(char c, int count) {
        char[] chars = new char[count];
        java.util.Arrays.fill(chars, c);
        return new String(chars);
    }
}
