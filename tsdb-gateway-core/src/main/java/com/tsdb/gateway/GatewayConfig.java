package com.tsdb.gateway;

import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.model.DataSourceConfig;

import java.util.ArrayList;
import java.util.List;

public class GatewayConfig {

    private int port;
    private String redisHost;
    private int redisPort;
    private String redisPassword;
    private int cacheTtlSeconds;
    private boolean authEnabled;
    private String jwtSecret;
    private long jwtExpirationMs;
    private List<DataSourceConfig> dataSources;
    private Boolean queryOptimizerEnabled;
    private Long slowQueryThresholdMs;
    private Boolean dataMaskingEnabled;

    public GatewayConfig() {
        this.port = 8080;
        this.redisPort = 6379;
        this.cacheTtlSeconds = 300;
        this.authEnabled = true;
        this.jwtExpirationMs = 3600000;
        this.dataSources = new ArrayList<>();
    }

    public static GatewayConfig defaultConfig() {
        GatewayConfig config = new GatewayConfig();
        config.setAuthEnabled(false);
        return config;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getRedisHost() {
        return redisHost;
    }

    public void setRedisHost(String redisHost) {
        this.redisHost = redisHost;
    }

    public int getRedisPort() {
        return redisPort;
    }

    public void setRedisPort(int redisPort) {
        this.redisPort = redisPort;
    }

    public String getRedisPassword() {
        return redisPassword;
    }

    public void setRedisPassword(String redisPassword) {
        this.redisPassword = redisPassword;
    }

    public int getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    public void setCacheTtlSeconds(int cacheTtlSeconds) {
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    public boolean isAuthEnabled() {
        return authEnabled;
    }

    public void setAuthEnabled(boolean authEnabled) {
        this.authEnabled = authEnabled;
    }

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public long getJwtExpirationMs() {
        return jwtExpirationMs;
    }

    public void setJwtExpirationMs(long jwtExpirationMs) {
        this.jwtExpirationMs = jwtExpirationMs;
    }

    public List<DataSourceConfig> getDataSources() {
        return dataSources;
    }

    public void setDataSources(List<DataSourceConfig> dataSources) {
        this.dataSources = dataSources;
    }

    public void addDataSource(DataSourceConfig dataSource) {
        if (this.dataSources == null) {
            this.dataSources = new ArrayList<>();
        }
        this.dataSources.add(dataSource);
    }

    public Boolean isQueryOptimizerEnabled() {
        return queryOptimizerEnabled;
    }

    public void setQueryOptimizerEnabled(Boolean queryOptimizerEnabled) {
        this.queryOptimizerEnabled = queryOptimizerEnabled;
    }

    public Long getSlowQueryThresholdMs() {
        return slowQueryThresholdMs;
    }

    public void setSlowQueryThresholdMs(Long slowQueryThresholdMs) {
        this.slowQueryThresholdMs = slowQueryThresholdMs;
    }

    public Boolean isDataMaskingEnabled() {
        return dataMaskingEnabled;
    }

    public void setDataMaskingEnabled(Boolean dataMaskingEnabled) {
        this.dataMaskingEnabled = dataMaskingEnabled;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final GatewayConfig config = new GatewayConfig();

        public Builder port(int port) {
            config.setPort(port);
            return this;
        }

        public Builder redis(String host, int port) {
            config.setRedisHost(host);
            config.setRedisPort(port);
            return this;
        }

        public Builder redisPassword(String password) {
            config.setRedisPassword(password);
            return this;
        }

        public Builder cacheTtl(int seconds) {
            config.setCacheTtlSeconds(seconds);
            return this;
        }

        public Builder authEnabled(boolean enabled) {
            config.setAuthEnabled(enabled);
            return this;
        }

        public Builder jwtSecret(String secret) {
            config.setJwtSecret(secret);
            return this;
        }

        public Builder jwtExpiration(long ms) {
            config.setJwtExpirationMs(ms);
            return this;
        }

        public Builder queryOptimizerEnabled(boolean enabled) {
            config.setQueryOptimizerEnabled(enabled);
            return this;
        }

        public Builder slowQueryThreshold(long ms) {
            config.setSlowQueryThresholdMs(ms);
            return this;
        }

        public Builder dataMaskingEnabled(boolean enabled) {
            config.setDataMaskingEnabled(enabled);
            return this;
        }

        public Builder addInfluxDB(String name, String host, int port, String database) {
            DataSourceConfig ds = new DataSourceConfig();
            ds.setName(name);
            ds.setType(DataSourceType.INFLUXDB);
            ds.setHost(host);
            ds.setPort(port);
            ds.setDatabase(database);
            ds.setEnabled(true);
            config.addDataSource(ds);
            return this;
        }

        public Builder addTimescaleDB(String name, String host, int port, String database, String username, String password) {
            DataSourceConfig ds = new DataSourceConfig();
            ds.setName(name);
            ds.setType(DataSourceType.TIMESCALEDB);
            ds.setHost(host);
            ds.setPort(port);
            ds.setDatabase(database);
            ds.setUsername(username);
            ds.setPassword(password);
            ds.setEnabled(true);
            config.addDataSource(ds);
            return this;
        }

        public Builder addPrometheus(String name, String host, int port) {
            DataSourceConfig ds = new DataSourceConfig();
            ds.setName(name);
            ds.setType(DataSourceType.PROMETHEUS);
            ds.setHost(host);
            ds.setPort(port);
            ds.setEnabled(true);
            config.addDataSource(ds);
            return this;
        }

        public GatewayConfig build() {
            return config;
        }
    }
}
