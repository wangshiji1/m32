package com.tsdb.gateway.api;

import com.tsdb.common.model.DataSourceConfig;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class DataSourceHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(DataSourceHandler.class);

    private final TsdbGateway gateway;

    public DataSourceHandler(TsdbGateway gateway) {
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

            if (path.endsWith("/test") && "POST".equalsIgnoreCase(method)) {
                handleTestConnection(exchange);
            } else if (path.endsWith("/test/all") && "POST".equalsIgnoreCase(method)) {
                handleTestAllConnections(exchange);
            } else if (path.contains("/") && path.split("/").length > 2) {
                handleDataSourceById(exchange, method);
            } else if ("GET".equalsIgnoreCase(method)) {
                handleListDataSources(exchange);
            } else if ("POST".equalsIgnoreCase(method)) {
                handleAddDataSource(exchange);
            } else if ("DELETE".equalsIgnoreCase(method)) {
                handleRemoveDataSource(exchange);
            } else {
                sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            logger.error("Error handling data source request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    private void handleListDataSources(HttpExchange exchange) throws IOException {
        List<DataSourceConfig> dataSources = gateway.getAllDataSources();
        sendResponse(exchange, 200, JsonUtils.toJson(dataSources));
    }

    private void handleAddDataSource(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        DataSourceConfig config = JsonUtils.fromJson(body, DataSourceConfig.class);

        if (config == null) {
            sendError(exchange, 400, "Invalid data source configuration");
            return;
        }

        gateway.registerDataSource(config);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Data source registered successfully");
        response.put("id", config.getId());
        sendResponse(exchange, 201, JsonUtils.toJson(response));
    }

    private void handleDataSourceById(HttpExchange exchange, String method) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String id = path.substring(path.lastIndexOf('/') + 1);

        if ("DELETE".equalsIgnoreCase(method)) {
            gateway.removeDataSource(id);
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", "Data source removed successfully");
            sendResponse(exchange, 200, JsonUtils.toJson(response));
        } else if ("GET".equalsIgnoreCase(method)) {
            List<DataSourceConfig> allConfigs = gateway.getAllDataSources();
            DataSourceConfig config = allConfigs.stream()
                    .filter(c -> id.equals(c.getId()))
                    .findFirst()
                    .orElse(null);

            if (config == null) {
                sendError(exchange, 404, "Data source not found");
            } else {
                sendResponse(exchange, 200, JsonUtils.toJson(config));
            }
        } else {
            sendError(exchange, 405, "Method Not Allowed");
        }
    }

    private void handleRemoveDataSource(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String id = path.substring(path.lastIndexOf('/') + 1);
        gateway.removeDataSource(id);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Data source removed successfully");
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleTestConnection(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        DataSourceConfig config = JsonUtils.fromJson(body, DataSourceConfig.class);

        if (config == null) {
            sendError(exchange, 400, "Invalid data source configuration");
            return;
        }

        boolean success = gateway.testDataSourceConnection(config.getId());
        Map<String, Object> response = new HashMap<>();
        response.put("success", success);
        response.put("message", success ? "Connection successful" : "Connection failed");
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleTestAllConnections(HttpExchange exchange) throws IOException {
        Map<String, Boolean> results = gateway.testAllConnections();
        sendResponse(exchange, 200, JsonUtils.toJson(results));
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
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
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
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        exchange.sendResponseHeaders(204, -1);
    }
}
