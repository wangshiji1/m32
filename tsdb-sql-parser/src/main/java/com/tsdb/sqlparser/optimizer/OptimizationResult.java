package com.tsdb.sqlparser.optimizer;

import com.tsdb.common.dto.QueryRequest;

import java.util.ArrayList;
import java.util.List;

public class OptimizationResult {

    private QueryRequest originalRequest;
    private QueryRequest optimizedRequest;
    private List<String> optimizations;
    private boolean optimized;

    public OptimizationResult() {
        this.optimizations = new ArrayList<>();
        this.optimized = false;
    }

    public QueryRequest getOriginalRequest() {
        return originalRequest;
    }

    public void setOriginalRequest(QueryRequest originalRequest) {
        this.originalRequest = originalRequest;
    }

    public QueryRequest getOptimizedRequest() {
        return optimizedRequest;
    }

    public void setOptimizedRequest(QueryRequest optimizedRequest) {
        this.optimizedRequest = optimizedRequest;
    }

    public List<String> getOptimizations() {
        return optimizations;
    }

    public void setOptimizations(List<String> optimizations) {
        this.optimizations = optimizations;
    }

    public boolean isOptimized() {
        return optimized;
    }

    public void setOptimized(boolean optimized) {
        this.optimized = optimized;
    }

    public String getOptimizationSummary() {
        if (!optimized || optimizations.isEmpty()) {
            return "No optimizations applied";
        }
        return String.join("; ", optimizations);
    }
}
