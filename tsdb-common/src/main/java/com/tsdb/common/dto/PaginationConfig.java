package com.tsdb.common.dto;

public class PaginationConfig {

    private int offset;
    private int limit;
    private String orderBy;
    private boolean descending;

    public PaginationConfig() {
        this.offset = 0;
        this.limit = 1000;
        this.descending = false;
    }

    public PaginationConfig(int offset, int limit) {
        this.offset = offset;
        this.limit = limit;
        this.descending = false;
    }

    public static PaginationConfig of(int offset, int limit) {
        return new PaginationConfig(offset, limit);
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }

    public String getOrderBy() {
        return orderBy;
    }

    public void setOrderBy(String orderBy) {
        this.orderBy = orderBy;
    }

    public boolean isDescending() {
        return descending;
    }

    public void setDescending(boolean descending) {
        this.descending = descending;
    }
}
