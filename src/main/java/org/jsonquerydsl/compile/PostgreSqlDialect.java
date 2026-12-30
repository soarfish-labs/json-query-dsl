package org.jsonquerydsl.compile;

import org.jsonquerydsl.compile.spi.SqlDialect;

/**
 * PostgreSQL 方言。按元数据中的大小写引用标识符，分页先绑定条数再绑定偏移量。
 */
public final class PostgreSqlDialect implements SqlDialect {

    @Override
    public String quote(String identifier) {
        return AnsiSqlDialect.quoteIdentifier(identifier);
    }

    @Override
    public String paginationClause() {
        return " LIMIT ? OFFSET ?";
    }

    @Override
    public String countExpression() {
        return "COUNT(1)";
    }
}
