package com.tsdb.gateway.api;

import com.tsdb.common.audit.SlowQueryReport;
import com.tsdb.common.utils.JsonUtils;
import com.tsdb.gateway.TsdbGateway;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public class AuditHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(AuditHandler.class);

    private final TsdbGateway gateway;

    public AuditHandler(TsdbGateway gateway) {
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
            } else if (path.endsWith("/report") && "GET".equalsIgnoreCase(method)) {
                handleGetReport(exchange);
            } else if (path.endsWith("/slow") && "GET".equalsIgnoreCase(method)) {
                handleGetSlowQueries(exchange);
            } else if (path.endsWith("/threshold") && "POST".equalsIgnoreCase(method)) {
                handleSetThreshold(exchange);
            } else if (path.endsWith("/clear") && "POST".equalsIgnoreCase(method)) {
                handleClear(exchange);
            } else if (path.endsWith("/enable") && "POST".equalsIgnoreCase(method)) {
                handleSetEnabled(exchange, true);
            } else if (path.endsWith("/disable") && "POST".equalsIgnoreCase(method)) {
                handleSetEnabled(exchange, false);
            } else {
                sendError(exchange, 404, "Not Found");
            }
        } catch (Exception e) {
            logger.error("Error handling audit request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    private void handleGetStats(HttpExchange exchange) throws IOException {
        Map<String, Object> stats = gateway.getSlowQueryLogger().getStatistics();
        sendResponse(exchange, 200, JsonUtils.toJson(stats));
    }

    private void handleGetReport(HttpExchange exchange) throws IOException {
        SlowQueryReport report = gateway.generateSlowQueryReport();
        sendResponse(exchange, 200, JsonUtils.toJson(report));
    }

    private void handleGetSlowQueries(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        int limit = 20;
        String type = "recent";

        if (query != null) {
            for (String param : query.split("&")) {
                String[] kv = param.split("=", 2);
                if (kv.length == 2) {
                    if ("limit".equals(kv[0])) {
                        try {
                            limit = Integer.parseInt(kv[1]);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    if ("type".equals(kv[0])) {
                        type = kv[1];
                    }
                }
            }
        }

        Object result;
        if ("top".equalsIgnoreCase(type)) {
            result = gateway.getSlowQueryLogger().getTopSlowQueries(limit);
        } else {
            result = gateway.getSlowQueryLogger().getRecentSlowQueries(limit);
        }

        sendResponse(exchange, 200, JsonUtils.toJson(result));
    }

    @SuppressWarnings("unchecked")
    private void handleSetThreshold(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, Object> payload = JsonUtils.fromJson(body, Map.class);

        if (payload != null && payload.containsKey("thresholdMs")) {
            long threshold = ((Number) payload.get("thresholdMs")).longValue();
            gateway.getSlowQueryLogger().setSlowQueryThresholdMs(threshold);

            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("thresholdMs", threshold);
            response.put("message", "Slow query threshold updated");
            sendResponse(exchange, 200, JsonUtils.toJson(response));
        } else {
            sendError(exchange, 400, "Missing thresholdMs parameter");
        }
    }

    private void handleClear(HttpExchange exchange) throws IOException {
        gateway.clearSlowQueryLogs();

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Slow query logs cleared");
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleSetEnabled(HttpExchange exchange, boolean enabled) throws IOException {
        gateway.getSlowQueryLogger().setEnabled(enabled);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("enabled", enabled);
        response.put("message", "Slow query logging " + (enabled ? "enabled" : "disabled"));
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private String readRequestBody(HttpExchange exchange) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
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
