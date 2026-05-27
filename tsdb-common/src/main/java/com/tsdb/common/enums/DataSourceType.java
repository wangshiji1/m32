package com.tsdb.common.enums;

public enum DataSourceType {

    INFLUXDB("influxdb", "InfluxDB 时序数据库"),
    TIMESCALEDB("timescaledb", "TimescaleDB 时序数据库"),
    PROMETHEUS("prometheus", "Prometheus 监控系统");

    private final String code;
    private final String description;

    DataSourceType(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static DataSourceType fromCode(String code) {
        for (DataSourceType type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown data source type: " + code);
    }
}
