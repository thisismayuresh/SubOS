package com.subos.lottery.common.api;

public record PageMeta(
        long totalItems,
        int itemCount,
        int itemsPerPage,
        int totalPages,
        int currentPage
) {

    public static PageMeta of(long totalItems, int itemCount, int itemsPerPage, int offset) {
        int safePageSize = Math.max(itemsPerPage, 1);
        int totalPages = (int) Math.max(1, Math.ceil((double) totalItems / safePageSize));
        int currentPage = (offset / safePageSize) + 1;
        return new PageMeta(totalItems, itemCount, safePageSize, totalPages, currentPage);
    }
}
