package com.tsdb.protocol;

import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.model.DataSourceConfig;

public class ProtocolAdapterFactory {

    private final InfluxDBAdapter influxDBAdapter;
    private final TimescaleDBAdapter timescaleDBAdapter;
    private final PrometheusAdapter prometheusAdapter;

    public ProtocolAdapterFactory() {
        this.influxDBAdapter = new InfluxDBAdapter();
        this.timescaleDBAdapter = new TimescaleDBAdapter();
        this.prometheusAdapter = new PrometheusAdapter();
    }

    public ProtocolAdapter getAdapter(DataSourceType type) {
        switch (type) {
            case INFLUXDB:
                return influxDBAdapter;
            case TIMESCALEDB:
                return timescaleDBAdapter;
            case PROMETHEUS:
                return prometheusAdapter;
            default:
                throw new IllegalArgumentException("Unsupported data source type: " + type);
        }
    }

    public ProtocolAdapter getAdapter(DataSourceConfig config) {
        return getAdapter(config.getType());
    }

    public void closeAll() {
        influxDBAdapter.close();
        timescaleDBAdapter.close();
        prometheusAdapter.close();
    }
}
