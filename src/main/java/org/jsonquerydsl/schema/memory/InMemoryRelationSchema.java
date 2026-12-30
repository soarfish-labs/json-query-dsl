package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.internal.RelationConditions;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 描述关联的两张表、连接列和默认连接行为。
 */
public final class InMemoryRelationSchema implements RelationSchema {

    private final String id;
    private final String fromTable;
    private final String toTable;
    private final List<RelationCondition> on;
    private final RelationCondition firstKey;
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
        this(id, fromTable, toTable, Collections.singletonList(RelationCondition.columns(fromColumn, toColumn)),
                cardinality, defaultJoin);
    }

    /**
     * 保存条件列表的只读副本，至少需要一对来源列和目标列。
     */
    public InMemoryRelationSchema(
            String id,
            String fromTable,
            String toTable,
            List<RelationCondition> on,
            Cardinality cardinality,
            JoinType defaultJoin
    ) {
        this.id = id;
        this.fromTable = fromTable;
        this.toTable = toTable;
        this.firstKey = RelationConditions.requireKey(id + ".on", on);
        this.on = Collections.unmodifiableList(new ArrayList<>(on));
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
        return firstKey.fromColumn();
    }

    @Override
    public String toColumn() {
        return firstKey.toColumn();
    }

    @Override
    public List<RelationCondition> on() {
        return on;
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
