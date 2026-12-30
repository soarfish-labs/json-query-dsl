package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.constructor.DuplicateKeyException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("schema")
class YamlRelationConditionTest {

    private static final String SCHEMA = "tables: [{name: customer}, {name: purchase}]\n"
            + "relations:\n"
            + "  - id: purchases\n"
            + "    fromTable: customer\n"
            + "    toTable: purchase\n";
    private static final String KEY = "{fromColumn: id, toColumn: customer_id}";

    @Test
    void preservesConditionOrderAndFixedValueTypes() {
        RelationSchema relation = load("cardinality: one_to_one\n"
                + "    defaultJoin: inner\n"
                + "    on:\n"
                + "      - {toColumn: deleted, value: 0}\n"
                + "      - {fromColumn: id, op: EQ, toColumn: customer_id}\n"
                + "      - {fromColumn: tenant_id, toColumn: tenant_id}\n"
                + "      - {toColumn: state, op: eq, value: ' READY '}\n"
                + "      - {toColumn: active, value: on}\n");

        assertEquals(Cardinality.ONE_TO_ONE, relation.cardinality());
        assertEquals(JoinType.INNER, relation.defaultJoin());
        assertEquals("id", relation.fromColumn());
        assertEquals("customer_id", relation.toColumn());
        List<RelationCondition> on = relation.on();
        assertEquals(5, on.size());
        assertTrue(on.get(0).isFixed());
        assertNull(on.get(0).fromColumn());
        assertEquals("deleted", on.get(0).toColumn());
        assertEquals(0, on.get(0).value());
        assertFalse(on.get(1).isFixed());
        assertEquals("tenant_id", on.get(2).fromColumn());
        assertEquals("tenant_id", on.get(2).toColumn());
        assertEquals(" READY ", on.get(3).value());
        assertEquals(Boolean.TRUE, on.get(4).value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"fromColumn: id\n    toColumn: customer_id", "on: [" + KEY + "]", "'on': [" + KEY + "]"})
    void acceptsLegacyAndSinglePairForms(String definition) {
        List<RelationCondition> on = load(definition).on();

        assertEquals(1, on.size());
        assertEquals("id", on.get(0).fromColumn());
        assertEquals("customer_id", on.get(0).toColumn());
    }

    @Test
    void rejectsDuplicatePlainAndQuotedOnKeys() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> load("on: [" + KEY + "]\n    'on': [" + KEY + "]"));

        assertTrue(error.getCause() instanceof DuplicateKeyException);
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "yes", "On", "ON"})
    void rejectsOtherBooleanKeys(String key) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> load(key + ": [" + KEY + "]"));

        assertTrue(error.getMessage().contains("relations[0] contains unknown key"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "on: []", "on: null", "on: " + KEY, "on: [{toColumn: state, value: READY}]",
            "fromColumn: id\n    on: [" + KEY + "]", "toColumn: null\n    on: [" + KEY + "]"
    })
    void rejectsMissingKeysAndMixedForms(String definition) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> load(definition));

        assertTrue(error.getMessage().contains("relations[0].on"), error::getMessage);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "null | on[1]",
            "{fromColumn: id} | on[1].toColumn",
            "{toColumn: deleted} | on[1]",
            "{fromColumn: ' ', toColumn: id} | on[1].fromColumn",
            "{fromColumn: id, toColumn: id, value: 0} | on[1]",
            "{fromColumn: id, toColumn: id, op: ne} | on[1].op",
            "{toColumn: deleted, op: null, value: 0} | on[1].op",
            "{toColumn: deleted, value: null} | on[1].value",
            "{toColumn: deleted, value: [0]} | on[1].value",
            "{toColumn: deleted, value: {x: 1}} | on[1].value",
            "{toColumn: deleted, value: 0, extra: x} | on[1]"
    })
    void rejectsInvalidConditionsAtTheirPaths(String condition, String path) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> load("on: [" + KEY + ", " + condition + "]"));

        assertTrue(error.getMessage().contains("relations[0]." + path), error::getMessage);
    }

    private static RelationSchema load(String definition) {
        return YamlQuerySchema.fromYaml(SCHEMA + "    " + definition + "\n").relation("purchases");
    }
}
