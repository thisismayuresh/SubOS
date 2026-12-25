package com.subos.lottery.common.api;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageResponse<T>(List<T> items, PageMeta meta) {

    public static <T> PageResponse<T> of(
            List<T> items,
            long totalItems,
            int limit,
            int offset
    ) {
        PageMeta meta = PageMeta.of(totalItems, items.size(), limit, offset);
        return new PageResponse<>(items, meta);
    }

    public static <T> PageResponse<T> from(Page<T> page, int limit, int offset) {
        return of(page.getContent(), page.getTotalElements(), limit, offset);
    }
}
