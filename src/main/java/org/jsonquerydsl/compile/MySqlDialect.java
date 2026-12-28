package org.jsonquerydsl.compile;

import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.JoinType;

/**
 * 使用 MySQL 标识符引用、分页和计数语法生成 SQL。
 */
public final class MySqlDialect implements SqlDialect {

    @Override
    public String quote(String identifier) {
        return "`" + identifier.replace("`", "``") + "`";
    }

    @Override
    public boolean supportsJoinType(JoinType type) {
        return type != JoinType.FULL;
    }

    @Override
    public String paginationClause() {
        return " LIMIT " + CompileContext.PLACEHOLDER + " OFFSET " + CompileContext.PLACEHOLDER;
    }

    @Override
    public String countExpression() {
        return "COUNT(1)";
    }
}
