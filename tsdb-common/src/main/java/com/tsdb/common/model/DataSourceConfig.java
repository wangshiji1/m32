package com.tsdb.common.model;

import com.tsdb.common.enums.DataSourceType;

public class DataSourceConfig {

    private String id;
    private String name;
    private DataSourceType type;
    private String host;
    private int port;
    private String database;
    private String username;
    private String password;
    private String token;
    private String url;
    private int timeoutMs;
    private boolean enabled;

    public DataSourceConfig() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public DataSourceType getType() {
        return type;
    }

    public void setType(DataSourceType type) {
        this.type = type;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getDatabase() {
        return database;
    }

    public void setDatabase(String database) {
        this.database = database;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getConnectionString() {
        switch (type) {
            case INFLUXDB:
                return String.format("http://%s:%d", host, port);
            case TIMESCALEDB:
                return String.format("jdbc:postgresql://%s:%d/%s", host, port, database);
            case PROMETHEUS:
                return String.format("http://%s:%d", host, port);
            default:
                throw new IllegalArgumentException("Unsupported data source type: " + type);
        }
    }
}
