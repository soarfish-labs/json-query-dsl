package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.FieldSchema;
import org.jsonquerydsl.schema.JoinType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("schema")
class InMemoryQuerySchemaTest {

    @Test
    @DisplayName("Preserves field order and uses the last definition for duplicate field IDs")
    void field_duplicateIds_returnsLastDefinition() {
        FieldSchema id = new InMemoryFieldSchema("id", "id", FieldType.INTEGER, true, true);
        FieldSchema oldName = new InMemoryFieldSchema("name", "old_name", FieldType.STRING, true, true);
        FieldSchema currentName = new InMemoryFieldSchema("name", "name", FieldType.STRING, true, true);
        List<FieldSchema> fields = new ArrayList<>(Arrays.asList(id, oldName, currentName));
        InMemoryTableSchema table = new InMemoryTableSchema("customer", "c", fields);
        fields.clear();

        assertEquals(Arrays.asList(id, oldName, currentName), new ArrayList<>(table.fields()));
        assertSame(currentName, table.field("name"));
        assertNull(table.field("missing"));
        assertThrows(UnsupportedOperationException.class, () -> table.fields().clear());
    }

    @Test
    @DisplayName("Uses the last definition for duplicate table and relation keys")
    void tableAndRelation_duplicateKeys_returnLastDefinitions() {
        InMemoryTableSchema oldTable = new InMemoryTableSchema("customer", "old", Collections.emptyList());
        InMemoryTableSchema customer = new InMemoryTableSchema("customer", "c", Collections.emptyList());
        InMemoryRelationSchema oldRelation = customerPurchases(JoinType.LEFT);
        InMemoryRelationSchema purchases = customerPurchases(JoinType.INNER);
        List<InMemoryTableSchema> tables = new ArrayList<>(Arrays.asList(oldTable, customer));
        List<InMemoryRelationSchema> relations = new ArrayList<>(Arrays.asList(oldRelation, purchases));
        InMemoryQuerySchema schema = new InMemoryQuerySchema(tables, relations);
        tables.clear();
        relations.clear();

        assertSame(customer, schema.table("customer"));
        assertSame(purchases, schema.relation("customer_purchases"));
        assertNull(schema.table("missing"));
        assertNull(schema.relation("missing"));
    }

    private static InMemoryRelationSchema customerPurchases(JoinType type) {
        return new InMemoryRelationSchema("customer_purchases", "customer", "purchase", "id", "customer_id",
                Cardinality.ONE_TO_MANY, type);
    }
}
