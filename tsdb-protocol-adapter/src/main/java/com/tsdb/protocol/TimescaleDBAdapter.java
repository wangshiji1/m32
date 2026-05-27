package com.tsdb.protocol;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.exception.QueryExecutionException;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;
import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.sqlparser.QueryGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.Instant;
import java.util.*;

public class TimescaleDBAdapter implements ProtocolAdapter {

    private static final Logger logger = LoggerFactory.getLogger(TimescaleDBAdapter.class);

    private final QueryGenerator queryGenerator;
    private final Map<String, Connection> connectionPool;

    public TimescaleDBAdapter() {
        this.queryGenerator = new QueryGenerator();
        this.connectionPool = new HashMap<>();
    }

    @Override
    public QueryResult executeQuery(QueryRequest request, DataSourceConfig config) {
        String sql = queryGenerator.generateTimescaleSQL(request);
        logger.debug("Executing TimescaleDB query: {} on {}", sql, config.getConnectionString());

        long startTime = System.currentTimeMillis();
        QueryResult result = new QueryResult();
        result.setQueryId(request.getQueryId());
        result.setSourceType(config.getType());
        result.setMetricName(request.getMetric());

        Connection conn = null;
        try {
            conn = getConnection(config);
            List<TimeSeriesPoint> points = executeSQL(conn, sql, request);
            result.setPoints(points);
            result.setMetadata(Map.of(
                    "query", sql,
                    "connection", config.getConnectionString()
            ));
        } catch (SQLException e) {
            logger.error("TimescaleDB query execution failed: {}", e.getMessage(), e);
            throw new QueryExecutionException(
                    "TimescaleDB query failed: " + e.getMessage(),
                    e,
                    config.getType().getCode(),
                    request.getMetric()
            );
        } catch (Exception e) {
            logger.error("TimescaleDB execution error: {}", e.getMessage(), e);
            throw new QueryExecutionException(
                    "TimescaleDB execution failed: " + e.getMessage(),
                    e,
                    config.getType().getCode(),
                    request.getMetric()
            );
        }

        result.setExecutionTimeMs(System.currentTimeMillis() - startTime);
        return result;
    }

    @Override
    public List<QueryResult> executeBatchQuery(List<QueryRequest> requests, DataSourceConfig config) {
        List<QueryResult> results = new ArrayList<>();
        for (QueryRequest request : requests) {
            results.add(executeQuery(request, config));
        }
        return results;
    }

    @Override
    public boolean testConnection(DataSourceConfig config) {
        try (Connection conn = getConnection(config)) {
            return conn != null && conn.isValid(5);
        } catch (SQLException e) {
            logger.warn("TimescaleDB connection test failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void close() {
        connectionPool.values().forEach(conn -> {
            try {
                if (conn != null && !conn.isClosed()) {
                    conn.close();
                }
            } catch (SQLException e) {
                logger.error("Error closing connection: {}", e.getMessage());
            }
        });
        connectionPool.clear();
        logger.info("TimescaleDBAdapter resources released");
    }

    private Connection getConnection(DataSourceConfig config) throws SQLException {
        String key = config.getId();
        Connection conn = connectionPool.get(key);

        if (conn != null && !conn.isClosed() && conn.isValid(5)) {
            return conn;
        }

        if (conn != null && !conn.isClosed()) {
            conn.close();
        }

        String url = config.getConnectionString();
        Properties props = new Properties();
        if (config.getUsername() != null) {
            props.setProperty("user", config.getUsername());
        }
        if (config.getPassword() != null) {
            props.setProperty("password", config.getPassword());
        }
        props.setProperty("defaultRowFetchSize", "10000");
        props.setProperty("maxResultBuffer", "100m");

        conn = DriverManager.getConnection(url, props);
        int timeout = config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 60000;
        conn.setNetworkTimeout(java.util.concurrent.Executors.newFixedThreadPool(2), timeout);

        connectionPool.put(key, conn);
        return conn;
    }

    private List<TimeSeriesPoint> executeSQL(Connection conn, String sql, QueryRequest request) throws SQLException {
        List<TimeSeriesPoint> points = new ArrayList<>();
        int fetchSize = 10000;
        int maxRows = 500000;

        if (request != null && request.getPagination() != null) {
            int limit = request.getPagination().getLimit();
            if (limit > 0 && limit < maxRows) {
                maxRows = limit;
            }
        }

        try (Statement stmt = conn.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            stmt.setFetchSize(fetchSize);
            stmt.setFetchDirection(ResultSet.FETCH_FORWARD);

            try (ResultSet rs = stmt.executeQuery(sql)) {
                ResultSetMetaData metaData = rs.getMetaData();
                int columnCount = metaData.getColumnCount();

                int count = 0;
                while (rs.next() && count < maxRows) {
                    TimeSeriesPoint point = new TimeSeriesPoint();
                    Map<String, Object> values = new HashMap<>();
                    Map<String, String> tags = new HashMap<>();

                    for (int i = 1; i <= columnCount; i++) {
                        String columnName = metaData.getColumnName(i);
                        int columnType = metaData.getColumnType(i);

                        if ("time".equalsIgnoreCase(columnName) || "bucket".equalsIgnoreCase(columnName)) {
                            Object timeObj = rs.getObject(i);
                            if (timeObj instanceof Timestamp) {
                                point.setTimestamp(((Timestamp) timeObj).getTime());
                            } else if (timeObj instanceof java.util.Date) {
                                point.setTimestamp(((java.util.Date) timeObj).getTime());
                            }
                        } else if ("tags".equalsIgnoreCase(columnName)) {
                            Object tagsObj = rs.getObject(i);
                            if (tagsObj instanceof java.sql.Array) {
                                Object[] tagArray = (Object[]) ((java.sql.Array) tagsObj).getArray();
                                for (Object tag : tagArray) {
                                    if (tag instanceof String) {
                                        String[] kv = ((String) tag).split("=", 2);
                                        if (kv.length == 2) {
                                            tags.put(kv[0], kv[1]);
                                        }
                                    }
                                }
                            }
                        } else {
                            Object value = rs.getObject(i);
                            if (value != null) {
                                if (value instanceof Number) {
                                    values.put(columnName, ((Number) value).doubleValue());
                                } else if (value instanceof Boolean) {
                                    values.put(columnName, value);
                                } else {
                                    values.put(columnName, value.toString());
                                }
                            }
                        }
                    }

                    point.setValues(values);
                    point.setTags(tags);
                    if (point.getTimestamp() != null) {
                        points.add(point);
                        count++;
                    }
                }
            }
        }

        return points;
    }
}
