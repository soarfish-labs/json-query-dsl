package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.compile.spi.SqlDialect;

/**
 * Oracle 和 SQL Server 共用的 OFFSET / FETCH 分页语法与绑定顺序。
 */
abstract class OffsetFetchDialect implements SqlDialect {

    @Override
    public String paginationClause() {
        return " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
    }

    @Override
    public String renderPagination(PageWindow window, CompileContext ctx) {
        ctx.bind(window.offset());
        ctx.bind(window.pageSize());
        return paginationClause();
    }

    @Override
    public String countExpression() {
        return "COUNT(1)";
    }
}
