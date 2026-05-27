package com.tsdb.sqlparser;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.utils.TimeUtils;

public class QueryGenerator {

    public String generateInfluxQL(QueryRequest request) {
        StringBuilder query = new StringBuilder("SELECT ");

        if (request.getAggregation() != null) {
            String field = request.getAggregationField() != null ? request.getAggregationField() : "*";
            query.append(request.getAggregation().getFunctionName().toUpperCase())
                 .append("(").append(field).append(")");
        } else if (request.getFields() != null && !request.getFields().isEmpty()) {
            query.append(String.join(", ", request.getFields()));
        } else {
            query.append("*");
        }

        query.append(" FROM ").append(request.getMetric());

        StringBuilder whereClause = new StringBuilder();
        if (request.getTimeRange() != null) {
            long start = request.getTimeRange().resolveStartTime();
            long end = request.getTimeRange().resolveEndTime();
            whereClause.append("time >= ").append(start).append("ms");
            whereClause.append(" AND time <= ").append(end).append("ms");
        }

        if (request.getTags() != null && !request.getTags().isEmpty()) {
            for (java.util.Map.Entry<String, String> entry : request.getTags().entrySet()) {
                if (whereClause.length() > 0) {
                    whereClause.append(" AND ");
                }
                whereClause.append(entry.getKey()).append(" = '").append(entry.getValue()).append("'");
            }
        }

        if (whereClause.length() > 0) {
            query.append(" WHERE ").append(whereClause);
        }

        if (request.getDownsampling() != null) {
            query.append(" GROUP BY time(").append(request.getDownsampling().getInterval()).append(")");
        }

        if (request.getPagination() != null) {
            if (request.getPagination().getOrderBy() != null) {
                query.append(" ORDER BY ").append(request.getPagination().getOrderBy());
                if (request.getPagination().isDescending()) {
                    query.append(" DESC");
                }
            }
            query.append(" LIMIT ").append(request.getPagination().getLimit());
            if (request.getPagination().getOffset() > 0) {
                query.append(" OFFSET ").append(request.getPagination().getOffset());
            }
        }

        return query.toString();
    }

    public String generateTimescaleSQL(QueryRequest request) {
        StringBuilder query = new StringBuilder("SELECT ");

        if (request.getAggregation() != null) {
            String field = request.getAggregationField() != null ? request.getAggregationField() : "value";
            query.append(request.getAggregation().getFunctionName().toUpperCase())
                 .append("(").append(field).append(")");
        } else if (request.getFields() != null && !request.getFields().isEmpty()) {
            query.append(String.join(", ", request.getFields()));
        } else {
            query.append("*");
        }

        query.append(" FROM ").append(request.getMetric());

        StringBuilder whereClause = new StringBuilder();
        if (request.getTimeRange() != null) {
            long start = request.getTimeRange().resolveStartTime();
            long end = request.getTimeRange().resolveEndTime();
            whereClause.append("time >= to_timestamp(").append(start / 1000.0).append(")");
            whereClause.append(" AND time <= to_timestamp(").append(end / 1000.0).append(")");
        }

        if (request.getTags() != null && !request.getTags().isEmpty()) {
            for (java.util.Map.Entry<String, String> entry : request.getTags().entrySet()) {
                if (whereClause.length() > 0) {
                    whereClause.append(" AND ");
                }
                whereClause.append("tags->>'").append(entry.getKey()).append("' = '").append(entry.getValue()).append("'");
            }
        }

        if (whereClause.length() > 0) {
            query.append(" WHERE ").append(whereClause);
        }

        if (request.getDownsampling() != null) {
            query.append(" GROUP BY time_bucket('").append(request.getDownsampling().getInterval())
                 .append("', time)");
        }

        if (request.getPagination() != null) {
            if (request.getPagination().getOrderBy() != null) {
                query.append(" ORDER BY ").append(request.getPagination().getOrderBy());
                if (request.getPagination().isDescending()) {
                    query.append(" DESC");
                }
            }
            query.append(" LIMIT ").append(request.getPagination().getLimit());
            if (request.getPagination().getOffset() > 0) {
                query.append(" OFFSET ").append(request.getPagination().getOffset());
            }
        }

        return query.toString();
    }

    public String generatePromQL(QueryRequest request) {
        StringBuilder query = new StringBuilder();

        if (request.getAggregation() != null) {
            query.append(request.getAggregation().getFunctionName().toLowerCase()).append("(");
        }

        query.append(request.getMetric());

        if (request.getTags() != null && !request.getTags().isEmpty()) {
            query.append("{");
            boolean first = true;
            for (java.util.Map.Entry<String, String> entry : request.getTags().entrySet()) {
                if (!first) {
                    query.append(",");
                }
                query.append(entry.getKey()).append("=\"").append(entry.getValue()).append("\"");
                first = false;
            }
            query.append("}");
        }

        if (request.getDownsampling() != null) {
            query.append("[").append(request.getDownsampling().getInterval()).append(":").append(request.getDownsampling().getInterval()).append("]");
        } else if (request.getTimeRange() != null) {
            long start = request.getTimeRange().resolveStartTime();
            long end = request.getTimeRange().resolveEndTime();
            long duration = end - start;
            query.append("[").append(TimeUtils.formatDuration(duration)).append("]");
        }

        if (request.getAggregation() != null) {
            query.append(")");
        }

        return query.toString();
    }

    public String generateQuery(QueryRequest request, DataSourceType sourceType) {
        switch (sourceType) {
            case INFLUXDB:
                return generateInfluxQL(request);
            case TIMESCALEDB:
                return generateTimescaleSQL(request);
            case PROMETHEUS:
                return generatePromQL(request);
            default:
                throw new IllegalArgumentException("Unsupported data source type: " + sourceType);
        }
    }
}
