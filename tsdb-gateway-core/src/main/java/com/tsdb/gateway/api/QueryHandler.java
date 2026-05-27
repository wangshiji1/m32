package com.tsdb.gateway.api;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.UnifiedQueryResult;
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

public class QueryHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(QueryHandler.class);

    private final TsdbGateway gateway;

    public QueryHandler(TsdbGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            handleCors(exchange);
            return;
        }

        try {
            String authToken = getAuthToken(exchange);

            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                handlePostQuery(exchange, authToken);
            } else if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                handleGetQuery(exchange, authToken);
            } else {
                sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            logger.error("Error handling query request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    private void handlePostQuery(HttpExchange exchange, String authToken) throws IOException {
        String body = readRequestBody(exchange);
        QueryRequest request = JsonUtils.fromJson(body, QueryRequest.class);

        if (request == null) {
            sendError(exchange, 400, "Invalid request body");
            return;
        }

        UnifiedQueryResult result = gateway.executeQuery(request, authToken);
        sendResponse(exchange, 200, JsonUtils.toJson(result));
    }

    private void handleGetQuery(HttpExchange exchange, String authToken) throws IOException {
        String query = getQueryParam(exchange, "q");
        if (query == null || query.isEmpty()) {
            sendError(exchange, 400, "Missing query parameter 'q'");
            return;
        }

        UnifiedQueryResult result = gateway.executeQuery(query, authToken);
        sendResponse(exchange, 200, JsonUtils.toJson(result));
    }

    private String getAuthToken(HttpExchange exchange) {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    private String getQueryParam(HttpExchange exchange, String name) {
        String query = exchange.getRequestURI().getQuery();
        if (query == null) {
            return null;
        }

        for (String param : query.split("&")) {
            String[] kv = param.split("=", 2);
            if (kv.length == 2 && name.equals(kv[0])) {
                return java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }
        }
        return null;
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
