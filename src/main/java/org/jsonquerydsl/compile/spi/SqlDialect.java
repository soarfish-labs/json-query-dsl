package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.schema.JoinType;

import java.util.StringJoiner;

/**
 * 定义目标数据库的标识符引用、连接支持、分页和计数语法。
 */
public interface SqlDialect {

    /**
     * 按目标数据库的规则引用单个标识符。
     */
    String quote(String identifier);

    /**
     * 按点号分段引用 FROM 和 JOIN 子句中的物理表名。
     */
    default String quoteTableName(String tableName) {
        StringJoiner qualified = new StringJoiner(".");
        for (String part : tableName.split("\\.", -1)) {
            qualified.add(quote(part));
        }
        return qualified.toString();
    }

    /**
     * 引用业务端提供的 SQL 表别名。默认与 {@link #quote(String)} 同。
     */
    default String quoteTableAlias(String alias) {
        return quote(alias);
    }

    /**
     * 引用结果列别名，用于 {@code AS} 及按别名引用输出列的子句。默认与 {@link #quote(String)} 同。
     */
    default String quoteAlias(String alias) {
        return quote(alias);
    }

    /**
     * 判断目标数据库是否支持指定的连接类型。默认支持所有内置类型。
     */
    default boolean supportsJoinType(JoinType type) {
        return true;
    }

    /**
     * 是否按底层列引用排序。默认按输出别名排序。
     */
    default boolean orderByUsesColumnRef() {
        return false;
    }

    /**
     * 未指定排序时，返回分页语法要求的 ORDER BY 子句（含前导空格）。
     */
    default String defaultOrderBy() {
        return "";
    }

    /**
     * 渲染已通过类型校验的 SUM、AVG、MIN 或 MAX。列引用已由编译器限定和引用。
     */
    default String renderAggregate(String function, String column, FieldType type) {
        return function + "(" + column + ")";
    }

    /**
     * 默认分页渲染使用的子句，含两个位置占位符（先 LIMIT 后 OFFSET）。
     */
    String paginationClause();

    /**
     * 渲染追加在主查询末尾的分页子句，并按其中的占位符顺序绑定参数。
     * 默认使用 {@link #paginationClause()}，先绑定每页条数，再绑定偏移量。
     */
    default String renderPagination(PageWindow window, CompileContext ctx) {
        ctx.bind(window.pageSize());
        ctx.bind(window.offset());
        return paginationClause();
    }

    /**
     * 计数表达式，如 {@code "COUNT(1)"}。
     */
    String countExpression();

    /**
     * 返回聚合计数派生表的别名，默认为 {@code dsl_cnt}。
     */
    default String countAlias() {
        return "dsl_cnt";
    }

    /**
     * 分组计数的内层投影，默认使用常量 {@code 1} 保留每组一行。
     */
    default String countDerivedExpression() {
        return "1";
    }

    /**
     * 返回计数子查询的投影。无分组时保留聚合表达式，使空输入仍可产生一行。
     */
    default String countSubqueryProjection(boolean grouped) {
        return grouped ? countDerivedExpression() : countExpression();
    }

    /**
     * 是否在 ORDER BY 中使用聚合表达式引用指标，并为 HAVING 谓词整体加括号。
     * HAVING 始终使用已解析的列或聚合表达式。
     */
    default boolean havingUsesAggregateExpression() {
        return false;
    }

    /**
     * 是否将外层关联列放在 EXISTS 等值条件前面，并省略顶层 EXISTS 的括号。
     */
    default boolean usesSequentialTableAliases() {
        return false;
    }
}
