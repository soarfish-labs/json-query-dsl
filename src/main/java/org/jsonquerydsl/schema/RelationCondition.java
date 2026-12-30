package org.jsonquerydsl.schema;

import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.internal.RelationConditions;
import org.jsonquerydsl.internal.SchemaKeys;

/**
 * 一项等值关联条件。列名使用物理名称，固定值绑定到目标表一侧。
 */
public final class RelationCondition {

    private final String fromColumn;
    private final String toColumn;
    private final Object value;

    private RelationCondition(String fromColumn, String toColumn, Object value) {
        this.fromColumn = fromColumn;
        this.toColumn = requireColumn(toColumn, SchemaKeys.TO_COLUMN);
        this.value = value;
    }

    /**
     * 比较来源表和目标表的两列。
     */
    public static RelationCondition columns(String fromColumn, String toColumn) {
        return new RelationCondition(requireColumn(fromColumn, SchemaKeys.FROM_COLUMN), toColumn, null);
    }

    /**
     * 将目标列与字符串、数字或布尔值参数比较。
     */
    public static RelationCondition fixed(String toColumn, Object value) {
        if (!RelationConditions.isFixedValue(value)) {
            throw DslErrors.invalidRelationValue(SchemaKeys.VALUE);
        }
        return new RelationCondition(null, toColumn, value);
    }

    private static String requireColumn(String column, String name) {
        if (column == null || column.trim().isEmpty()) {
            throw DslErrors.relationColumnRequired(name);
        }
        return column;
    }

    public boolean isFixed() {
        return fromColumn == null;
    }

    /**
     * 固定值条件没有来源列，返回 {@code null}。
     */
    public String fromColumn() {
        return fromColumn;
    }

    public String toColumn() {
        return toColumn;
    }

    /**
     * 列对条件没有绑定值，返回 {@code null}。
     */
    public Object value() {
        return value;
    }
}
