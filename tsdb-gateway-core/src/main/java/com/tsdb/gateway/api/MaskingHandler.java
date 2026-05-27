package com.tsdb.gateway.api;

import com.tsdb.common.mask.DataMaskingRule;
import com.tsdb.common.mask.DataMaskingEngine;
import com.tsdb.common.utils.JsonUtils;
import com.tsdb.gateway.TsdbGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class MaskingHandler implements HttpHandler {

    private static final Logger logger = LoggerFactory.getLogger(MaskingHandler.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final TsdbGateway gateway;

    public MaskingHandler(TsdbGateway gateway) {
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
            } else if (path.endsWith("/rules") && "GET".equalsIgnoreCase(method)) {
                handleGetRules(exchange);
            } else if (path.endsWith("/rules") && "POST".equalsIgnoreCase(method)) {
                handleAddRule(exchange);
            } else if (path.contains("/rules/") && "DELETE".equalsIgnoreCase(method)) {
                handleDeleteRule(exchange);
            } else if (path.endsWith("/enable") && "POST".equalsIgnoreCase(method)) {
                handleSetEnabled(exchange, true);
            } else if (path.endsWith("/disable") && "POST".equalsIgnoreCase(method)) {
                handleSetEnabled(exchange, false);
            } else if (path.endsWith("/rules/defaults") && "POST".equalsIgnoreCase(method)) {
                handleAddDefaults(exchange);
            } else if (path.endsWith("/rules/clear") && "POST".equalsIgnoreCase(method)) {
                handleClearRules(exchange);
            } else {
                sendError(exchange, 404, "Not Found: " + path);
            }
        } catch (Exception e) {
            logger.error("Error handling masking request: {}", e.getMessage(), e);
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    private void handleGetStats(HttpExchange exchange) throws IOException {
        Map<String, Object> stats = gateway.getDataMaskingEngine().getStatistics();
        sendResponse(exchange, 200, JsonUtils.toJson(stats));
    }

    private void handleGetRules(HttpExchange exchange) throws IOException {
        Collection<DataMaskingRule> rules = gateway.getDataMaskingEngine().getAllRules();
        sendResponse(exchange, 200, JsonUtils.toJson(rules));
    }

    private void handleAddRule(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        JsonNode root = objectMapper.readTree(body);

        String name = root.path("name").asText();
        String typeStr = root.path("type").asText("MASK_ALL");
        String metricPattern = root.path("metricPattern").asText(".*");

        DataMaskingRule.MaskType type;
        try {
            type = DataMaskingRule.MaskType.valueOf(typeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, "Invalid mask type: " + typeStr);
            return;
        }

        DataMaskingRule rule = new DataMaskingRule(name, type, metricPattern);

        if (root.has("fieldNames")) {
            Set<String> fieldNames = JsonUtils.toList(root.path("fieldNames").toString(), String.class)
                    .stream().collect(Collectors.toSet());
            rule.setFieldNames(fieldNames);
        }

        if (root.has("tagNames")) {
            Set<String> tagNames = JsonUtils.toList(root.path("tagNames").toString(), String.class)
                    .stream().collect(Collectors.toSet());
            rule.setTagNames(tagNames);
        }

        if (root.has("params")) {
            JsonNode paramsNode = root.path("params");
            paramsNode.fields().forEachRemaining(e -> rule.addParam(e.getKey(), e.getValue().asText()));
        }

        if (root.has("priority")) {
            rule.setPriority(root.path("priority").asInt(0));
        }

        rule.setEnabled(root.path("enabled").asBoolean(true));

        gateway.getDataMaskingEngine().addRule(rule);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Rule added successfully");
        response.put("ruleName", name);
        sendResponse(exchange, 201, JsonUtils.toJson(response));
    }

    private void handleDeleteRule(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String ruleName = path.substring(path.lastIndexOf('/') + 1);

        if (gateway.getDataMaskingEngine().getRule(ruleName) == null) {
            sendError(exchange, 404, "Rule not found: " + ruleName);
            return;
        }

        gateway.getDataMaskingEngine().removeRule(ruleName);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Rule deleted: " + ruleName);
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleSetEnabled(HttpExchange exchange, boolean enabled) throws IOException {
        gateway.getDataMaskingEngine().setEnabled(enabled);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("enabled", enabled);
        response.put("message", "Data masking " + (enabled ? "enabled" : "disabled"));
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleAddDefaults(HttpExchange exchange) throws IOException {
        gateway.getDataMaskingEngine().addDefaultRules();

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Default rules added");
        response.put("totalRules", gateway.getDataMaskingEngine().getAllRules().size());
        sendResponse(exchange, 200, JsonUtils.toJson(response));
    }

    private void handleClearRules(HttpExchange exchange) throws IOException {
        gateway.getDataMaskingEngine().clearRules();

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "All rules cleared");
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
