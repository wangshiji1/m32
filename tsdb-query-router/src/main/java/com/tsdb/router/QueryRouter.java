package com.tsdb.router;

import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.exception.QueryExecutionException;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;
import com.tsdb.protocol.ProtocolAdapter;
import com.tsdb.protocol.ProtocolAdapterFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.*;

public class QueryRouter {

    private static final Logger logger = LoggerFactory.getLogger(QueryRouter.class);

    private final ProtocolAdapterFactory adapterFactory;
    private final Map<String, DataSourceConfig> dataSourceRegistry;
    private final ExecutorService executorService;

    public QueryRouter() {
        this.adapterFactory = new ProtocolAdapterFactory();
        this.dataSourceRegistry = new ConcurrentHashMap<>();
        this.executorService = Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors() / 2)
        );
    }

    public QueryRouter(ProtocolAdapterFactory adapterFactory) {
        this.adapterFactory = adapterFactory;
        this.dataSourceRegistry = new ConcurrentHashMap<>();
        this.executorService = Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors() / 2)
        );
    }

    public void registerDataSource(DataSourceConfig config) {
        if (config.getId() == null || config.getId().isEmpty()) {
            config.setId(UUID.randomUUID().toString());
        }
        dataSourceRegistry.put(config.getId(), config);
        logger.info("Registered data source: {} ({})", config.getName(), config.getType());
    }

    public void removeDataSource(String dataSourceId) {
        DataSourceConfig config = dataSourceRegistry.remove(dataSourceId);
        if (config != null) {
            logger.info("Removed data source: {} ({})", config.getName(), config.getType());
        }
    }

    public List<DataSourceConfig> getAllDataSources() {
        return new ArrayList<>(dataSourceRegistry.values());
    }

    public List<DataSourceConfig> getDataSourcesByType(DataSourceType type) {
        return dataSourceRegistry.values().stream()
                .filter(config -> config.getType() == type && config.isEnabled())
                .toList();
    }

    public List<QueryResult> routeQuery(QueryRequest request) {
        List<DataSourceType> targetTypes = request.getDataSources();
        if (targetTypes == null || targetTypes.isEmpty()) {
            targetTypes = Arrays.asList(DataSourceType.values());
        }

        List<QueryResult> results = new ArrayList<>();
        List<CompletableFuture<QueryResult>> futures = new ArrayList<>();

        for (DataSourceType type : targetTypes) {
            List<DataSourceConfig> configs = getDataSourcesByType(type);
            for (DataSourceConfig config : configs) {
                if (!config.isEnabled()) {
                    continue;
                }

                CompletableFuture<QueryResult> future = CompletableFuture.supplyAsync(() -> {
                    try {
                        ProtocolAdapter adapter = adapterFactory.getAdapter(config);
                        return adapter.executeQuery(request, config);
                    } catch (Exception e) {
                        logger.error("Query execution failed for {}: {}", config.getName(), e.getMessage());
                        QueryResult errorResult = new QueryResult();
                        errorResult.setQueryId(request.getQueryId());
                        errorResult.setSourceType(config.getType());
                        errorResult.setMetricName(request.getMetric());
                        errorResult.setMetadata(Map.of(
                                "error", e.getMessage(),
                                "dataSource", config.getName()
                        ));
                        return errorResult;
                    }
                }, executorService);

                futures.add(future);
            }
        }

        for (CompletableFuture<QueryResult> future : futures) {
            try {
                QueryResult result = future.get(30, TimeUnit.SECONDS);
                if (result != null) {
                    results.add(result);
                }
            } catch (TimeoutException e) {
                logger.error("Query execution timed out");
                throw new QueryExecutionException("Query execution timed out after 30 seconds");
            } catch (ExecutionException | InterruptedException e) {
                logger.error("Query execution failed: {}", e.getMessage());
                if (e.getCause() instanceof QueryExecutionException) {
                    throw (QueryExecutionException) e.getCause();
                }
                throw new QueryExecutionException("Query execution failed: " + e.getMessage(), e);
            }
        }

        return results;
    }

    public List<QueryResult> routeQueryParallel(QueryRequest request) {
        return routeQuery(request);
    }

    public Map<String, QueryResult> routeQueryToAll(QueryRequest request) {
        Map<String, QueryResult> results = new HashMap<>();
        List<QueryResult> queryResults = routeQuery(request);

        for (QueryResult result : queryResults) {
            String key = result.getSourceType() != null ? result.getSourceType().getCode() : "unknown";
            results.put(key, result);
        }

        return results;
    }

    public void shutdown() {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
        adapterFactory.closeAll();
        logger.info("QueryRouter shutdown complete");
    }

    public boolean testConnection(String dataSourceId) {
        DataSourceConfig config = dataSourceRegistry.get(dataSourceId);
        if (config == null) {
            return false;
        }

        ProtocolAdapter adapter = adapterFactory.getAdapter(config);
        return adapter.testConnection(config);
    }

    public Map<String, Boolean> testAllConnections() {
        Map<String, Boolean> results = new HashMap<>();
        for (DataSourceConfig config : dataSourceRegistry.values()) {
            try {
                ProtocolAdapter adapter = adapterFactory.getAdapter(config);
                results.put(config.getId(), adapter.testConnection(config));
            } catch (Exception e) {
                results.put(config.getId(), false);
            }
        }
        return results;
    }
}
