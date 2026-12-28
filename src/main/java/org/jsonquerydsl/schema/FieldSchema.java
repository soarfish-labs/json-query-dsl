package org.jsonquerydsl.schema;

import org.jsonquerydsl.ast.FieldType;

/**
 * 字段标识、物理列名、逻辑类型和可用性。
 */
public interface FieldSchema {

    /**
     * DSL 中的字段标识。
     */
    String id();

    /**
     * 字段对应的物理列名。
     */
    String column();

    /**
     * 字段的逻辑类型。
     */
    FieldType type();

    /**
     * 是否可用于过滤、分组和排序。默认允许。
     */
    default boolean queryable() {
        return true;
    }

    /**
     * 是否可作为返回列。默认允许。
     */
    default boolean returnable() {
        return true;
    }
}
