package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FieldType;

/**
 * 将受支持的指标令牌渲染为 SQL 聚合表达式。
 */
public interface MetricFunction {

    /**
     * 是否支持该指标令牌（如 {@code record_count} 或 {@code count_distinct:field}）。
     */
    boolean supports(String metric);

    /**
     * 渲染指标的 SQL 表达式；需要引用字段时通过 {@link ColumnResolver} 解析。
     */
    String render(String metric, ColumnResolver columns, SqlDialect dialect);

    /**
     * 返回指标的结果列类型，默认为 {@code DECIMAL}。
     */
    default FieldType resultType(String metric) {
        return FieldType.DECIMAL;
    }

    /**
     * 结合字段类型确定结果列类型。默认沿用 {@link #resultType(String)}。
     */
    default FieldType resultType(String metric, ColumnResolver columns) {
        return resultType(metric);
    }
}
