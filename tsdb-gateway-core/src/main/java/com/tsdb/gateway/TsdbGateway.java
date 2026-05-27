package com.tsdb.gateway;

import com.tsdb.auth.AuthManager;
import com.tsdb.auth.UserContext;
import com.tsdb.cache.RedisCacheManager;
import com.tsdb.common.audit.SlowQueryLogger;
import com.tsdb.common.audit.SlowQueryRecord;
import com.tsdb.common.audit.SlowQueryReport;
import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.mask.DataMaskingEngine;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;
import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.common.model.UnifiedQueryResult;
import com.tsdb.merger.ResultMerger;
import com.tsdb.router.QueryRouter;
import com.tsdb.sqlparser.UnifiedQueryParser;
import com.tsdb.sqlparser.optimizer.OptimizationResult;
import com.tsdb.sqlparser.optimizer.QueryOptimizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class TsdbGateway {

    private static final Logger logger = LoggerFactory.getLogger(TsdbGateway.class);

    private final UnifiedQueryParser queryParser;
    private final QueryOptimizer queryOptimizer;
    private final QueryRouter queryRouter;
    private final ResultMerger resultMerger;
    private final AuthManager authManager;
    private final RedisCacheManager cacheManager;
    private final SlowQueryLogger slowQueryLogger;
    private final DataMaskingEngine dataMaskingEngine;

    public TsdbGateway() {
        this.queryParser = new UnifiedQueryParser();
        this.queryOptimizer = new QueryOptimizer();
        this.queryRouter = new QueryRouter();
        this.resultMerger = new ResultMerger();
        this.authManager = new AuthManager();
        this.cacheManager = new RedisCacheManager();
        this.slowQueryLogger = new SlowQueryLogger();
        this.dataMaskingEngine = new DataMaskingEngine();
        this.dataMaskingEngine.addDefaultRules();
    }

    public TsdbGateway(GatewayConfig config) {
        this.queryParser = new UnifiedQueryParser();
        this.queryOptimizer = new QueryOptimizer();
        this.queryRouter = new QueryRouter();
        this.resultMerger = new ResultMerger();
        this.authManager = new AuthManager();
        this.slowQueryLogger = new SlowQueryLogger();
        this.dataMaskingEngine = new DataMaskingEngine();
        this.dataMaskingEngine.addDefaultRules();

        if (config.getRedisHost() != null && !config.getRedisHost().isEmpty()) {
            this.cacheManager = new RedisCacheManager(
                    config.getRedisHost(),
                    config.getRedisPort(),
                    config.getRedisPassword(),
                    config.getCacheTtlSeconds()
            );
        } else {
            this.cacheManager = new RedisCacheManager();
        }

        if (config.getDataSources() != null) {
            for (DataSourceConfig ds : config.getDataSources()) {
                this.queryRouter.registerDataSource(ds);
            }
        }

        if (config.isQueryOptimizerEnabled() != null) {
            this.queryOptimizer.setEnabled(config.isQueryOptimizerEnabled());
        }
        if (config.getSlowQueryThresholdMs() != null) {
            this.slowQueryLogger.setSlowQueryThresholdMs(config.getSlowQueryThresholdMs());
        }
        if (config.isDataMaskingEnabled() != null) {
            this.dataMaskingEngine.setEnabled(config.isDataMaskingEnabled());
        }
    }

    public UnifiedQueryResult executeQuery(String query, String authToken) {
        long startTime = System.currentTimeMillis();

        UserContext user = null;
        if (authToken != null && !authToken.isEmpty()) {
            user = authManager.authorize(authToken);
            authManager.checkPermission(user, "query:read");
        }

        String queryId = UUID.randomUUID().toString();
        logger.info("Executing query [{}]: {}", queryId, query);

        QueryRequest request = queryParser.parse(query);
        request.setQueryId(queryId);

        OptimizationResult optResult = queryOptimizer.optimize(request);
        if (optResult.isOptimized()) {
            request = optResult.getOptimizedRequest();
            logger.info("Query [{}] optimized: {}", queryId, optResult.getOptimizationSummary());
        }

        if (user != null) {
            authManager.checkMetricAccess(user, request.getMetric());
            request.setTags(authManager.applyTagFilters(user, request.getTags()));
        }

        if (request.isUseCache() && cacheManager.isEnabled()) {
            String cacheKey = request.generateCacheKey();
            UnifiedQueryResult cached = cacheManager.get(cacheKey);
            if (cached != null) {
                cached.setQueryId(queryId);
                if (optResult.isOptimized()) {
                    cached.getMetadata().put("optimizationsApplied", optResult.getOptimizationSummary());
                }
                logger.info("Query [{}] served from cache", queryId);
                return cached;
            }
        }

        List<QueryResult> rawResults = queryRouter.routeQuery(request);

        UnifiedQueryResult mergedResult = resultMerger.merge(
                rawResults,
                request.getAggregation(),
                request.getDownsampling(),
                request.getPagination()
        );

        if (user != null) {
            mergedResult.setMergedPoints(filterPointsByTagPermissions(user, mergedResult.getMergedPoints()));
        }

        dataMaskingEngine.applyMasking(mergedResult, request.getMetric());

        mergedResult.setQueryId(queryId);
        mergedResult.setTotalExecutionTimeMs(System.currentTimeMillis() - startTime);

        if (optResult.isOptimized()) {
            mergedResult.getMetadata().put("optimizationsApplied", optResult.getOptimizationSummary());
        }

        if (slowQueryLogger.isSlowQuery(mergedResult.getTotalExecutionTimeMs())) {
            SlowQueryRecord record = new SlowQueryRecord(
                    queryId,
                    request.getMetric(),
                    query,
                    mergedResult.getTotalExecutionTimeMs()
            );
            record.setStartTime(startTime);
            record.setEndTime(System.currentTimeMillis());
            record.setResultCount(mergedResult.getMergedPoints().size());
            record.setSourceTypes(String.join(",", mergedResult.getSourceTypes()));
            if (user != null) {
                record.setUsername(user.getUsername());
            }
            slowQueryLogger.recordQuery(record);
        }

        if (request.isUseCache() && cacheManager.isEnabled()) {
            String cacheKey = request.generateCacheKey();
            cacheManager.put(cacheKey, mergedResult, request.getCacheTimeoutSeconds());
        }

        logger.info("Query [{}] completed in {}ms, returned {} points",
                queryId, mergedResult.getTotalExecutionTimeMs(), mergedResult.getMergedPoints().size());

        return mergedResult;
    }

    public UnifiedQueryResult executeQuery(QueryRequest request, String authToken) {
        long startTime = System.currentTimeMillis();

        UserContext user = null;
        if (authToken != null && !authToken.isEmpty()) {
            user = authManager.authorize(authToken);
            authManager.checkPermission(user, "query:read");
        }

        if (request.getQueryId() == null || request.getQueryId().isEmpty()) {
            request.setQueryId(UUID.randomUUID().toString());
        }

        logger.info("Executing query [{}]: metric={}", request.getQueryId(), request.getMetric());

        OptimizationResult optResult = queryOptimizer.optimize(request);
        if (optResult.isOptimized()) {
            request = optResult.getOptimizedRequest();
            logger.info("Query [{}] optimized: {}", request.getQueryId(), optResult.getOptimizationSummary());
        }

        if (user != null) {
            authManager.checkMetricAccess(user, request.getMetric());
            request.setTags(authManager.applyTagFilters(user, request.getTags()));
        }

        if (request.isUseCache() && cacheManager.isEnabled()) {
            String cacheKey = request.generateCacheKey();
            UnifiedQueryResult cached = cacheManager.get(cacheKey);
            if (cached != null) {
                cached.setQueryId(request.getQueryId());
                if (optResult.isOptimized()) {
                    cached.getMetadata().put("optimizationsApplied", optResult.getOptimizationSummary());
                }
                logger.info("Query [{}] served from cache", request.getQueryId());
                return cached;
            }
        }

        List<QueryResult> rawResults = queryRouter.routeQuery(request);

        UnifiedQueryResult mergedResult = resultMerger.merge(
                rawResults,
                request.getAggregation(),
                request.getDownsampling(),
                request.getPagination()
        );

        if (user != null) {
            mergedResult.setMergedPoints(filterPointsByTagPermissions(user, mergedResult.getMergedPoints()));
        }

        dataMaskingEngine.applyMasking(mergedResult, request.getMetric());

        mergedResult.setQueryId(request.getQueryId());
        mergedResult.setTotalExecutionTimeMs(System.currentTimeMillis() - startTime);

        if (optResult.isOptimized()) {
            mergedResult.getMetadata().put("optimizationsApplied", optResult.getOptimizationSummary());
        }

        if (slowQueryLogger.isSlowQuery(mergedResult.getTotalExecutionTimeMs())) {
            SlowQueryRecord record = new SlowQueryRecord(
                    request.getQueryId(),
                    request.getMetric(),
                    request.generateCacheKey(),
                    mergedResult.getTotalExecutionTimeMs()
            );
            record.setStartTime(startTime);
            record.setEndTime(System.currentTimeMillis());
            record.setResultCount(mergedResult.getMergedPoints().size());
            record.setSourceTypes(String.join(",", mergedResult.getSourceTypes()));
            if (user != null) {
                record.setUsername(user.getUsername());
            }
            slowQueryLogger.recordQuery(record);
        }

        if (request.isUseCache() && cacheManager.isEnabled()) {
            String cacheKey = request.generateCacheKey();
            cacheManager.put(cacheKey, mergedResult, request.getCacheTimeoutSeconds());
        }

        logger.info("Query [{}] completed in {}ms, returned {} points",
                request.getQueryId(), mergedResult.getTotalExecutionTimeMs(), mergedResult.getMergedPoints().size());

        return mergedResult;
    }

    private List<TimeSeriesPoint> filterPointsByTagPermissions(UserContext user, List<TimeSeriesPoint> points) {
        if (user == null || points == null || points.isEmpty()) {
            return points;
        }

        Map<String, Set<String>> allowedTags = user.getAllowedTags();
        Map<String, Set<String>> deniedTags = user.getDeniedTags();

        if ((allowedTags == null || allowedTags.isEmpty()) &&
            (deniedTags == null || deniedTags.isEmpty())) {
            return points;
        }

        List<TimeSeriesPoint> filtered = new ArrayList<>();
        for (TimeSeriesPoint point : points) {
            boolean allowed = true;

            if (point.getTags() != null) {
                for (Map.Entry<String, String> tag : point.getTags().entrySet()) {
                    String tagKey = tag.getKey();
                    String tagValue = tag.getValue();

                    if (!user.isTagValueAllowed(tagKey, tagValue)) {
                        allowed = false;
                        break;
                    }
                }
            }

            if (allowed) {
                filtered.add(point);
            }
        }

        if (filtered.size() != points.size()) {
            logger.info("Filtered {} points due to tag permissions, retained {} points",
                    points.size() - filtered.size(), filtered.size());
        }

        return filtered;
    }

    public void registerDataSource(DataSourceConfig config) {
        queryRouter.registerDataSource(config);
    }

    public void removeDataSource(String dataSourceId) {
        queryRouter.removeDataSource(dataSourceId);
    }

    public List<DataSourceConfig> getAllDataSources() {
        return queryRouter.getAllDataSources();
    }

    public List<DataSourceConfig> getDataSourcesByType(DataSourceType type) {
        return queryRouter.getDataSourcesByType(type);
    }

    public boolean testDataSourceConnection(String dataSourceId) {
        return queryRouter.testConnection(dataSourceId);
    }

    public Map<String, Boolean> testAllConnections() {
        return queryRouter.testAllConnections();
    }

    public String authenticateUser(String username, String password) {
        return authManager.authenticate(username, password);
    }

    public void registerUser(UserContext user) {
        authManager.registerUser(user);
    }

    public Map<String, Object> getCacheStats() {
        return cacheManager.getCacheStats();
    }

    public void invalidateCache(String key) {
        cacheManager.invalidate(key);
    }

    public void invalidateMetricCache(String metricName) {
        cacheManager.invalidateMetric(metricName);
    }

    public void invalidateAllCache() {
        cacheManager.invalidateAll();
    }

    public void shutdown() {
        queryRouter.shutdown();
        cacheManager.close();
        logger.info("TSDB Gateway shutdown complete");
    }

    public UnifiedQueryParser getQueryParser() {
        return queryParser;
    }

    public QueryRouter getQueryRouter() {
        return queryRouter;
    }

    public ResultMerger getResultMerger() {
        return resultMerger;
    }

    public AuthManager getAuthManager() {
        return authManager;
    }

    public RedisCacheManager getCacheManager() {
        return cacheManager;
    }

    public QueryOptimizer getQueryOptimizer() {
        return queryOptimizer;
    }

    public SlowQueryLogger getSlowQueryLogger() {
        return slowQueryLogger;
    }

    public DataMaskingEngine getDataMaskingEngine() {
        return dataMaskingEngine;
    }

    public SlowQueryReport generateSlowQueryReport() {
        return slowQueryLogger.generateReport();
    }

    public void clearSlowQueryLogs() {
        slowQueryLogger.clear();
    }
}
