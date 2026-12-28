package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.schema.FieldSchema;

/**
 * 描述字段的标识、列名、类型和可用性。
 */
public final class InMemoryFieldSchema implements FieldSchema {

    private final String id;
    private final String column;
    private final FieldType type;
    private final boolean queryable;
    private final boolean returnable;

    public InMemoryFieldSchema(String id, String column, FieldType type, boolean queryable, boolean returnable) {
        this.id = id;
        this.column = column;
        this.type = type;
        this.queryable = queryable;
        this.returnable = returnable;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String column() {
        return column;
    }

    @Override
    public FieldType type() {
        return type;
    }

    @Override
    public boolean queryable() {
        return queryable;
    }

    @Override
    public boolean returnable() {
        return returnable;
    }
}
