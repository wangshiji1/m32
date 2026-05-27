package com.tsdb.protocol;

import com.tsdb.common.dto.QueryRequest;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.common.model.QueryResult;

import java.util.List;

public interface ProtocolAdapter {

    QueryResult executeQuery(QueryRequest request, DataSourceConfig config);

    List<QueryResult> executeBatchQuery(List<QueryRequest> requests, DataSourceConfig config);

    boolean testConnection(DataSourceConfig config);

    void close();
}
