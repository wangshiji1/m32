package com.tsdb.gateway.api;

import com.tsdb.common.utils.JsonUtils;
import com.tsdb.gateway.TsdbGateway;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class HealthHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(HealthHandler.class);

    private final TsdbGateway gateway;

    public HealthHandler(TsdbGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            handleCors(exchange);
            return;
        }

        try {
            String path = exchange.getRequestURI().getPath();

            if (path.endsWith("/health") || path.endsWith("/status")) {
                handleHealth(exchange);
            } else if (path.endsWith("/info")) {
                handleInfo(exchange);
            } else {
                Map<String, Object> response = new HashMap<>();
                response.put("name", "TSDB Gateway");
                response.put("version", "1.0.0");
                response.put("status", "running");
                sendResponse(exchange, 200, JsonUtils.toJson(response));
            }
        } catch (Exception e) {
            logger.error("Error handling health request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error");
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", System.currentTimeMillis());

        Map<String, Object> dataSources = new HashMap<>();
        for (var ds : gateway.getAllDataSources()) {
            dataSources.put(ds.getName(), gateway.testDataSourceConnection(ds.getId()));
        }
        health.put("dataSources", dataSources);

        health.put("cache", gateway.getCacheStats());

        sendResponse(exchange, 200, JsonUtils.toJson(health));
    }

    private void handleInfo(HttpExchange exchange) throws IOException {
        Map<String, Object> info = new HashMap<>();
        info.put("name", "TSDB Gateway - Time Series Data Unified Query Gateway");
        info.put("version", "1.0.0");
        info.put("description", "Unified query gateway for InfluxDB, TimescaleDB, and Prometheus");

        Map<String, Object> capabilities = new HashMap<>();
        capabilities.put("supportedDatabases", new String[]{"InfluxDB", "TimescaleDB", "Prometheus"});
        capabilities.put("features", new String[]{
                "Unified SQL-like query syntax",
                "Cross-database query routing",
                "Multi-source data aggregation",
                "Data downsampling",
                "Pagination support",
                "Filtering support",
                "Redis caching",
                "JWT authentication",
                "Role-based access control",
                "Tag-level data permission",
                "Query auto-optimization",
                "Slow query auditing",
                "Data masking engine"
        });
        info.put("capabilities", capabilities);

        Map<String, Object> endpoints = new HashMap<>();
        endpoints.put("query", Map.of(
                "POST", "/api/query",
                "GET", "/api/query?q=<query_string>"
        ));
        endpoints.put("dataSources", Map.of(
                "GET", "/api/datasources",
                "POST", "/api/datasources",
                "DELETE", "/api/datasources/{id}"
        ));
        endpoints.put("auth", Map.of(
                "POST", "/api/auth/login",
                "POST", "/api/auth/verify"
        ));
        endpoints.put("cache", Map.of(
                "GET", "/api/cache/stats",
                "POST", "/api/cache/invalidate",
                "POST", "/api/cache/invalidate/metric",
                "POST", "/api/cache/invalidate/all"
        ));
        endpoints.put("audit", Map.of(
                "GET", "/api/audit/stats",
                "GET", "/api/audit/report",
                "GET", "/api/audit/slow",
                "POST", "/api/audit/threshold",
                "POST", "/api/audit/clear"
        ));
        endpoints.put("masking", Map.of(
                "GET", "/api/masking/stats",
                "GET", "/api/masking/rules",
                "POST", "/api/masking/rules",
                "DELETE", "/api/masking/rules/{name}",
                "POST", "/api/masking/rules/defaults",
                "POST", "/api/masking/rules/clear"
        ));
        endpoints.put("health", Map.of(
                "GET", "/api/health",
                "GET", "/api/info"
        ));
        info.put("endpoints", endpoints);

        sendResponse(exchange, 200, JsonUtils.toJson(info));
    }

    private void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
        byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        exchange.sendResponseHeaders(statusCode, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    private void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        Map<String, Object> error = new HashMap<>();
        error.put("error", true);
        error.put("code", statusCode);
        error.put("message", message);
        sendResponse(exchange, statusCode, JsonUtils.toJson(error));
    }

    private void handleCors(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        exchange.sendResponseHeaders(204, -1);
    }
}
