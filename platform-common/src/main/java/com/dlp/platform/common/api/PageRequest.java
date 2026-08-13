package com.dlp.platform.common.api;

import com.dlp.platform.common.exception.ValidationException;

import java.util.List;

/**
 * 统一分页请求。页码从 1 开始，每页大小 1-100（默认 20）。
 * 构造时即校验，非法直接抛 ValidationException（对应各域 Req 的分页校验条款）。
 */
public class PageRequest {

    private final int page;
    private final int size;

    public PageRequest(Integer page, Integer size) {
        int p = page == null ? ApiConstants.DEFAULT_PAGE_NUMBER : page;
        int s = size == null ? ApiConstants.DEFAULT_PAGE_SIZE : size;
        if (p < 1) {
            throw new ValidationException("页码不能小于 1，实际：" + p);
        }
        if (s < ApiConstants.MIN_PAGE_SIZE || s > ApiConstants.MAX_PAGE_SIZE) {
            throw new ValidationException(
                    "每页大小必须在 " + ApiConstants.MIN_PAGE_SIZE + "-" + ApiConstants.MAX_PAGE_SIZE + " 之间，实际：" + s);
        }
        this.page = p;
        this.size = s;
    }

    public static PageRequest of(Integer page, Integer size) {
        return new PageRequest(page, size);
    }

    public static PageRequest defaults() {
        return new PageRequest(null, null);
    }

    public int getPage() {
        return page;
    }

    public int getSize() {
        return size;
    }

    /** 偏移量（0-based），供仓储层 LIMIT/OFFSET 使用。 */
    public long offset() {
        return (long) (page - 1) * size;
    }

    /** 根据总数计算总页数。 */
    public int totalPages(long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) ((total + size - 1) / size);
    }

    /** 校验 page 是否在 [1, totalPages] 范围内（totalPages 可为 0）。 */
    public void assertWithin(long total) {
        int tp = totalPages(total);
        if (tp > 0 && page > tp) {
            throw new ValidationException("页码超出范围：总页数 " + tp + "，请求页码 " + page);
        }
    }

    /** 当总条数为 0 时的空页。 */
    public static <T> Page<T> empty(PageRequest req) {
        return new Page<>(List.of(), 0L, req.getPage(), req.getSize(), 0);
    }
}
