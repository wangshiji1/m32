package com.tsdb.protocol;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.exception.QueryExecutionException;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;
import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.common.utils.TimeUtils;
import com.tsdb.sqlparser.QueryGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;

public class InfluxDBAdapter implements ProtocolAdapter {

    private static final Logger logger = LoggerFactory.getLogger(InfluxDBAdapter.class);

    private final QueryGenerator queryGenerator;

    public InfluxDBAdapter() {
        this.queryGenerator = new QueryGenerator();
    }

    @Override
    public QueryResult executeQuery(QueryRequest request, DataSourceConfig config) {
        String influxQL = queryGenerator.generateInfluxQL(request);
        logger.debug("Executing InfluxDB query: {} on {}", influxQL, config.getConnectionString());

        long startTime = System.currentTimeMillis();
        QueryResult result = new QueryResult();
        result.setQueryId(request.getQueryId());
        result.setSourceType(config.getType());
        result.setMetricName(request.getMetric());

        try {
            List<TimeSeriesPoint> points = executeInfluxQL(influxQL, config);
            result.setPoints(points);
            result.setMetadata(Map.of(
                    "query", influxQL,
                    "connection", config.getConnectionString()
            ));
        } catch (Exception e) {
            logger.error("InfluxDB query execution failed: {}", e.getMessage(), e);
            throw new QueryExecutionException(
                    "InfluxDB query failed: " + e.getMessage(),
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
        try {
            String testQuery = "SELECT * FROM /.*/ LIMIT 1";
            executeInfluxQL(testQuery, config);
            return true;
        } catch (Exception e) {
            logger.warn("InfluxDB connection test failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void close() {
        logger.info("InfluxDBAdapter resources released");
    }

    private List<TimeSeriesPoint> executeInfluxQL(String influxQL, DataSourceConfig config) {
        List<TimeSeriesPoint> points = new ArrayList<>();

        String url = config.getConnectionString();
        if (url == null || url.isEmpty()) {
            url = String.format("http://%s:%d/query", config.getHost(), config.getPort());
        } else {
            url = url + "/query";
        }

        String db = config.getDatabase() != null ? config.getDatabase() : "default";
        String fullUrl = url + "?db=" + db + "&q=" + java.net.URLEncoder.encode(influxQL, java.nio.charset.StandardCharsets.UTF_8);

        try {
            java.net.URL obj = new java.net.URL(fullUrl);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) obj.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 5000);
            conn.setReadTimeout(config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 5000);

            if (config.getUsername() != null && !config.getUsername().isEmpty()) {
                String auth = config.getUsername() + ":" + (config.getPassword() != null ? config.getPassword() : "");
                String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes());
                conn.setRequestProperty("Authorization", "Basic " + encodedAuth);
            }

            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                String response = new String(conn.getInputStream().readAllBytes());
                points = parseInfluxResponse(response);
            } else {
                throw new QueryExecutionException("InfluxDB returned HTTP " + responseCode);
            }

            conn.disconnect();
        } catch (QueryExecutionException e) {
            throw e;
        } catch (Exception e) {
            throw new QueryExecutionException("Failed to execute InfluxDB query: " + e.getMessage(), e);
        }

        return points;
    }

    private List<TimeSeriesPoint> parseInfluxResponse(String response) {
        List<TimeSeriesPoint> points = new ArrayList<>();

        try {
            com.fasterxml.jackson.databind.JsonNode root = com.fasterxml.jackson.databind.JsonNodeFactory.instance.objectNode();
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            root = mapper.readTree(response);

            com.fasterxml.jackson.databind.JsonNode results = root.get("results");
            if (results != null && results.isArray()) {
                for (com.fasterxml.jackson.databind.JsonNode result : results) {
                    com.fasterxml.jackson.databind.JsonNode series = result.get("series");
                    if (series != null && series.isArray()) {
                        for (com.fasterxml.jackson.databind.JsonNode serie : series) {
                            String name = serie.has("name") ? serie.get("name").asText() : "";
                            Map<String, String> tags = new HashMap<>();

                            if (serie.has("tags")) {
                                com.fasterxml.jackson.databind.JsonNode tagsNode = serie.get("tags");
                                tagsNode.fields().forEachRemaining(e -> tags.put(e.getKey(), e.getValue().asText()));
                            }

                            if (serie.has("columns") && serie.has("values")) {
                                List<String> columns = new ArrayList<>();
                                serie.get("columns").forEach(c -> columns.add(c.asText()));

                                for (com.fasterxml.jackson.databind.JsonNode valueRow : serie.get("values")) {
                                    TimeSeriesPoint point = new TimeSeriesPoint();
                                    Map<String, Object> values = new HashMap<>();
                                    Map<String, String> pointTags = new HashMap<>(tags);

                                    for (int i = 0; i < columns.size() && i < valueRow.size(); i++) {
                                        String column = columns.get(i);
                                        com.fasterxml.jackson.databind.JsonNode value = valueRow.get(i);

                                        if ("time".equals(column)) {
                                            try {
                                                point.setTimestamp(Instant.parse(value.asText()).toEpochMilli());
                                            } catch (Exception e) {
                                                point.setTimestamp(value.asLong());
                                            }
                                        } else {
                                            if (value.isNumber()) {
                                                values.put(column, value.numberValue());
                                            } else if (value.isBoolean()) {
                                                values.put(column, value.asBoolean());
                                            } else {
                                                values.put(column, value.asText());
                                            }
                                        }
                                    }

                                    point.setValues(values);
                                    point.setTags(pointTags);
                                    if (point.getTimestamp() != null) {
                                        points.add(point);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Failed to parse InfluxDB response: {}", e.getMessage(), e);
        }

        return points;
    }
}
