package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("schema")
class InMemoryRelationSchemaTest {

    @Test
    void snapshotsConditionsAndExposesFirstColumnPair() {
        RelationCondition active = RelationCondition.fixed("active", true);
        RelationCondition customer = RelationCondition.columns("id", "customer_id");
        RelationCondition tenant = RelationCondition.columns("tenant_id", "tenant_id");
        List<RelationCondition> conditions = new ArrayList<>(Arrays.asList(active, customer, tenant));
        RelationSchema relation = purchases(conditions);
        conditions.clear();

        assertEquals(Arrays.asList(active, customer, tenant), relation.on());
        assertThrows(UnsupportedOperationException.class, () -> relation.on().clear());
        assertEquals("id", relation.fromColumn());
        assertEquals("customer_id", relation.toColumn());
    }

    @Test
    void rejectsMissingOrIncompleteJoinKeys() {
        RelationCondition key = RelationCondition.columns("id", "customer_id");
        assertThrows(IllegalArgumentException.class, () -> purchases(null));
        assertThrows(IllegalArgumentException.class, () -> purchases(Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> purchases(Arrays.asList(key, null)));
        assertThrows(IllegalArgumentException.class,
                () -> purchases(Collections.singletonList(RelationCondition.fixed("deleted", 0))));
    }

    @Test
    void factoriesRejectInvalidColumnsAndValues() {
        assertThrows(IllegalArgumentException.class, () -> RelationCondition.columns(null, "id"));
        assertThrows(IllegalArgumentException.class, () -> RelationCondition.columns("id", " "));
        assertThrows(IllegalArgumentException.class, () -> RelationCondition.fixed("active", null));
        assertThrows(IllegalArgumentException.class, () -> RelationCondition.fixed("active", new Object()));
    }

    @Test
    void adaptsLegacySingleColumnImplementations() {
        RelationSchema legacy = new RelationSchema() {
            @Override
            public String id() {
                return "purchases";
            }

            @Override
            public String fromTable() {
                return "customer";
            }

            @Override
            public String toTable() {
                return "purchase";
            }

            @Override
            public String fromColumn() {
                return "id";
            }

            @Override
            public String toColumn() {
                return "customer_id";
            }

            @Override
            public Cardinality cardinality() {
                return Cardinality.ONE_TO_MANY;
            }

            @Override
            public JoinType defaultJoin() {
                return JoinType.LEFT;
            }
        };

        List<RelationCondition> on = legacy.on();
        assertEquals(1, on.size());
        assertFalse(on.get(0).isFixed());
        assertEquals(legacy.fromColumn(), on.get(0).fromColumn());
        assertEquals(legacy.toColumn(), on.get(0).toColumn());
    }

    private static RelationSchema purchases(List<RelationCondition> on) {
        return new InMemoryRelationSchema("purchases", "customer", "purchase", on,
                Cardinality.ONE_TO_MANY, JoinType.LEFT);
    }
}
