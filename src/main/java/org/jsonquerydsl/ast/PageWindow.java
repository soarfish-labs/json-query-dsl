package org.jsonquerydsl.ast;

import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.error.DslText;

/**
 * 生效的页码、每页条数、分页偏移量和提示。
 */
public final class PageWindow {

    /**
     * 默认每页条数。
     */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /**
     * 每页条数上限。超限时截断。
     */
    public static final int MAX_PAGE_SIZE = 200;
    /**
     * 页码上限。超限时截断。
     */
    public static final int MAX_PAGE_NUM = 100000;
    /**
     * 分页偏移上限。超限时抛出异常。
     */
    public static final long MAX_OFFSET = 100000L;

    private final int pageNum;
    private final int pageSize;
    private final long offset;
    private final String note;

    private PageWindow(int pageNum, int pageSize, long offset, String note) {
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        this.offset = offset;
        this.note = note;
    }

    /**
     * 应用分页的默认值和上下限。每页条数超限时记录截断提示。偏移量超限时抛出异常。
     */
    public static PageWindow of(Integer rawPageNum, Integer rawPageSize) {
        int size = rawPageSize == null ? DEFAULT_PAGE_SIZE : rawPageSize;
        if (size < 1) {
            size = 1;
        }
        int num = rawPageNum == null ? 1 : rawPageNum;
        if (num < 1) {
            num = 1;
        }

        String note = null;
        if (size > MAX_PAGE_SIZE) {
            note = DslText.format(DslMessages.PAGE_SIZE_TRUNCATED, MAX_PAGE_SIZE);
            size = MAX_PAGE_SIZE;
        }
        if (num > MAX_PAGE_NUM) {
            num = MAX_PAGE_NUM;
        }

        long offset = (long) (num - 1) * size;
        if (offset > MAX_OFFSET) {
            throw DslErrors.offsetExceeded(MAX_OFFSET);
        }
        return new PageWindow(num, size, offset, note);
    }

    public int pageNum() {
        return pageNum;
    }

    public int pageSize() {
        return pageSize;
    }

    /**
     * 返回实际使用的分页偏移量。
     */
    public long offset() {
        return offset;
    }

    public String note() {
        return note;
    }
}
