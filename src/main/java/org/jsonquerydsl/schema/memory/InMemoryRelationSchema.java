package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationSchema;

/**
 * 描述关联的两张表、连接列和默认连接行为。
 */
public final class InMemoryRelationSchema implements RelationSchema {

    private final String id;
    private final String fromTable;
    private final String toTable;
    private final String fromColumn;
    private final String toColumn;
    private final Cardinality cardinality;
    private final JoinType defaultJoin;

    public InMemoryRelationSchema(
            String id,
            String fromTable,
            String toTable,
            String fromColumn,
            String toColumn,
            Cardinality cardinality,
            JoinType defaultJoin
    ) {
        this.id = id;
        this.fromTable = fromTable;
        this.toTable = toTable;
        this.fromColumn = fromColumn;
        this.toColumn = toColumn;
        this.cardinality = cardinality;
        this.defaultJoin = defaultJoin;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String fromTable() {
        return fromTable;
    }

    @Override
    public String toTable() {
        return toTable;
    }

    @Override
    public String fromColumn() {
        return fromColumn;
    }

    @Override
    public String toColumn() {
        return toColumn;
    }

    @Override
    public Cardinality cardinality() {
        return cardinality;
    }

    @Override
    public JoinType defaultJoin() {
        return defaultJoin;
    }
}
