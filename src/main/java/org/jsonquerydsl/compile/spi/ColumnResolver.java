package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.schema.FieldSchema;

/**
 * 解析指标引用的列及其元数据。
 */
@FunctionalInterface
public interface ColumnResolver {

    /**
     * 解析字段标识为 SQL 列引用（如 {@code t.col}）；字段不存在即报错。
     */
    String columnRef(String fieldId);

    /**
     * 返回指标源字段的元数据。仅提供 SQL 列引用的解析器默认返回 {@code null}。
     */
    default FieldSchema fieldSchema(String fieldId) {
        return null;
    }
}
