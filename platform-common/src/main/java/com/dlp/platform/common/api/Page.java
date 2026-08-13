package com.dlp.platform.common.api;

import java.util.List;

/**
 * 统一分页响应。含当前页数据、总记录数、当前页码、每页大小与总页数。
 * 对应各服务域接口返回的 *Page（AuditPage/EventPage/AlertPage/LogPage 等）。
 */
public class Page<T> {

    private final List<T> data;
    private final long totalCount;
    private final int pageNumber;
    private final int pageSize;
    private final int totalPages;

    public Page(List<T> data, long totalCount, int pageNumber, int pageSize, int totalPages) {
        this.data = data == null ? List.of() : List.copyOf(data);
        this.totalCount = Math.max(0, totalCount);
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        this.totalPages = totalPages;
    }

    public static <T> Page<T> of(List<T> data, long totalCount, PageRequest req) {
        int totalPages = req.totalPages(totalCount);
        return new Page<>(data, totalCount, req.getPage(), req.getSize(), totalPages);
    }

    /** 空结果页（总数为 0，对应 Req 4.3 / 9.2 / 12.9 等"无匹配返回空且总数 0"）。 */
    public static <T> Page<T> empty(PageRequest req) {
        return new Page<>(List.of(), 0L, req.getPage(), req.getSize(), 0);
    }

    public List<T> getData() {
        return data;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public int getPageNumber() {
        return pageNumber;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public boolean isEmpty() {
        return data.isEmpty();
    }
}
