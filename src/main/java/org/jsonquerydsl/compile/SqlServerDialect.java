package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.FieldType;

/**
 * SQL Server 2012 及以上版本。需要稳定分页时，调用方应提供唯一排序键。
 */
public final class SqlServerDialect extends OffsetFetchDialect {

    @Override
    public String quote(String identifier) {
        return "[" + identifier.replace("]", "]]") + "]";
    }

    @Override
    public String defaultOrderBy() {
        return " ORDER BY (SELECT NULL)";
    }

    @Override
    public String countSubqueryProjection(boolean grouped) {
        // 派生表中的常量或聚合表达式必须有列名。
        return super.countSubqueryProjection(grouped) + " AS [n]";
    }

    @Override
    public String renderAggregate(String function, String column, FieldType type) {
        // SQL Server 的 AVG(int) 和 SUM(int) 默认都返回 int。
        if (type == FieldType.INTEGER && ("AVG".equals(function) || "SUM".equals(function))) {
            column = "CAST(" + column + " AS DECIMAL(38, 0))";
        }
        return super.renderAggregate(function, column, type);
    }
}
