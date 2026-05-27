package com.tsdb.protocol;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.exception.QueryExecutionException;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;
import com.tsdb.common.model.TimeSeriesPoint;
import com.tsdb.sqlparser.QueryGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

public class PrometheusAdapter implements ProtocolAdapter {

    private static final Logger logger = LoggerFactory.getLogger(PrometheusAdapter.class);

    private final QueryGenerator queryGenerator;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public PrometheusAdapter() {
        this.queryGenerator = new QueryGenerator();
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public QueryResult executeQuery(QueryRequest request, DataSourceConfig config) {
        String promQL = queryGenerator.generatePromQL(request);
        logger.debug("Executing Prometheus query: {} on {}", promQL, config.getConnectionString());

        long startTime = System.currentTimeMillis();
        QueryResult result = new QueryResult();
        result.setQueryId(request.getQueryId());
        result.setSourceType(config.getType());
        result.setMetricName(request.getMetric());

        try {
            List<TimeSeriesPoint> points = executePromQL(promQL, request, config);
            result.setPoints(points);
            result.setMetadata(Map.of(
                    "query", promQL,
                    "connection", config.getConnectionString()
            ));
        } catch (Exception e) {
            logger.error("Prometheus query execution failed: {}", e.getMessage(), e);
            throw new QueryExecutionException(
                    "Prometheus query failed: " + e.getMessage(),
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
            String url = config.getConnectionString() + "/api/v1/query?query=up";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .timeout(Duration.ofMillis(config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 5000))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200;
        } catch (Exception e) {
            logger.warn("Prometheus connection test failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void close() {
        logger.info("PrometheusAdapter resources released");
    }

    private List<TimeSeriesPoint> executePromQL(String promQL, QueryRequest request, DataSourceConfig config) throws Exception {
        String baseUrl = config.getConnectionString();
        long endTime = System.currentTimeMillis() / 1000;
        long startTime;

        if (request.getTimeRange() != null) {
            startTime = request.getTimeRange().resolveStartTime() / 1000;
        } else {
            startTime = endTime - 3600;
        }

        String step = "60";
        if (request.getDownsampling() != null) {
            step = String.valueOf(request.getDownsampling().getIntervalMs() / 1000);
        }

        String url = String.format("%s/api/v1/query_range?query=%s&start=%d&end=%d&step=%s",
                baseUrl,
                URLEncoder.encode(promQL, StandardCharsets.UTF_8),
                startTime,
                endTime,
                step
        );

        HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(java.net.URI.create(url))
                .timeout(Duration.ofMillis(config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 30000))
                .GET()
                .build();

        if (config.getToken() != null && !config.getToken().isEmpty()) {
            httpRequest = HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .timeout(Duration.ofMillis(config.getTimeoutMs() > 0 ? config.getTimeoutMs() : 30000))
                    .header("Authorization", "Bearer " + config.getToken())
                    .GET()
                    .build();
        }

        HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new QueryExecutionException("Prometheus returned HTTP " + response.statusCode());
        }

        return parsePrometheusResponse(response.body());
    }

    private List<TimeSeriesPoint> parsePrometheusResponse(String responseBody) {
        List<TimeSeriesPoint> points = new ArrayList<>();

        try {
            JsonNode root = objectMapper.readTree(responseBody);
            String status = root.path("status").asText();

            if (!"success".equals(status)) {
                String errorType = root.path("errorType").asText();
                String error = root.path("error").asText();
                throw new QueryExecutionException(
                        "Prometheus query error: " + errorType + " - " + error
                );
            }

            JsonNode data = root.path("data");
            JsonNode resultArray = data.path("result");

            if (resultArray.isArray()) {
                for (JsonNode result : resultArray) {
                    JsonNode metric = result.path("metric");
                    Map<String, String> tags = new HashMap<>();

                    Iterator<Map.Entry<String, JsonNode>> fields = metric.fields();
                    while (fields.hasNext()) {
                        Map.Entry<String, JsonNode> entry = fields.next();
                        tags.put(entry.getKey(), entry.getValue().asText());
                    }

                    JsonNode values = result.path("values");
                    if (values.isArray()) {
                        for (JsonNode valuePair : values) {
                            if (valuePair.isArray() && valuePair.size() >= 2) {
                                long timestamp = (long) (valuePair.get(0).asDouble() * 1000);
                                String valueStr = valuePair.get(1).asText();

                                TimeSeriesPoint point = new TimeSeriesPoint();
                                point.setTimestamp(timestamp);
                                point.setTags(new HashMap<>(tags));

                                Map<String, Object> valuesMap = new HashMap<>();
                                try {
                                    valuesMap.put("value", Double.parseDouble(valueStr));
                                } catch (NumberFormatException e) {
                                    valuesMap.put("value", valueStr);
                                }
                                point.setValues(valuesMap);

                                points.add(point);
                            }
                        }
                    }
                }
            }
        } catch (QueryExecutionException e) {
            throw e;
        } catch (Exception e) {
            logger.error("Failed to parse Prometheus response: {}", e.getMessage(), e);
            throw new QueryExecutionException("Failed to parse Prometheus response: " + e.getMessage(), e);
        }

        return points;
    }
}
