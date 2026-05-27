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

public class CacheHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(CacheHandler.class);

    private final TsdbGateway gateway;

    public CacheHandler(TsdbGateway gateway) {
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
            String method = exchange.getRequestMethod();

            if (path.endsWith("/stats") && "GET".equalsIgnoreCase(method)) {
                handleGetStats(exchange);
            } else if (path.endsWith("/invalidate") && "POST".equalsIgnoreCase(method)) {
                handleInvalidate(exchange);
            } else if (path.endsWith("/invalidate/metric") && "POST".equalsIgnoreCase(method)) {
                handleInvalidateMetric(exchange);
            } else if (path.endsWith("/invalidate/all") && "POST".equalsIgnoreCase(method)) {
                handleInvalidateAll(exchange);
            } else {
                sendError(exchange, 404, "Not Found");
            }
        } catch (Exception e) {
            logger.error("Error handling cache request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    private void handleGetStats(HttpExchange exchange) throws IOException {
        Map<String, Object> stats = gateway.getCacheStats();
        sendResponse(exchange, 200, JsonUtils.toJson(stats));
    }

    @SuppressWarnings("unchecked")
    private void handleInvalidate(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        String key = null;

        if (query != null) {
            for (String param : query.split("&")) {
                String[] kv = param.split("=", 2);
                if (kv.length == 2 && "key".equals(kv[0])) {
                    key = java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                }
            }
        }

        if (key == null) {
            sendError(exchange, 400, "Missing 'key' parameter");
            return;
        }

        gateway.invalidateCache(key);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Cache invalidated for key: " + key);
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    @SuppressWarnings("unchecked")
    private void handleInvalidateMetric(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        String metric = null;

        if (query != null) {
            for (String param : query.split("&")) {
                String[] kv = param.split("=", 2);
                if (kv.length == 2 && "metric".equals(kv[0])) {
                    metric = java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                }
            }
        }

        if (metric == null) {
            sendError(exchange, 400, "Missing 'metric' parameter");
            return;
        }

        gateway.invalidateMetricCache(metric);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Cache invalidated for metric: " + metric);
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleInvalidateAll(HttpExchange exchange) throws IOException {
        gateway.invalidateAllCache();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "All cache invalidated");
        sendResponse(exchange, 200, JsonUtils.toJson(response));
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
