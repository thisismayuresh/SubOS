package com.subos.lottery.common.api;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class OffsetPageRequest implements Pageable {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 100;

    private final int offset;
    private final int limit;
    private final Sort sort;

    private OffsetPageRequest(int offset, int limit, Sort sort) {
        this.offset = Math.max(offset, 0);
        this.limit = Math.min(Math.max(limit, 1), MAX_LIMIT);
        this.sort = sort == null ? Sort.unsorted() : sort;
    }

    public static OffsetPageRequest of(int offset, int limit) {
        return new OffsetPageRequest(offset, limit, Sort.unsorted());
    }

    public static OffsetPageRequest of(int offset, int limit, Sort sort) {
        return new OffsetPageRequest(offset, limit, sort);
    }

    @Override
    public int getPageNumber() {
        return offset / limit;
    }

    @Override
    public int getPageSize() {
        return limit;
    }

    @Override
    public long getOffset() {
        return offset;
    }

    @Override
    public Sort getSort() {
        return sort;
    }

    @Override
    public Pageable next() {
        return new OffsetPageRequest(offset + limit, limit, sort);
    }

    @Override
    public Pageable previousOrFirst() {
        int previousOffset = Math.max(offset - limit, 0);
        return new OffsetPageRequest(previousOffset, limit, sort);
    }

    @Override
    public Pageable first() {
        return new OffsetPageRequest(0, limit, sort);
    }

    @Override
    public Pageable withPage(int pageNumber) {
        int requestedOffset = Math.max(pageNumber, 0) * limit;
        return new OffsetPageRequest(requestedOffset, limit, sort);
    }

    @Override
    public boolean hasPrevious() {
        return offset > 0;
    }
}
