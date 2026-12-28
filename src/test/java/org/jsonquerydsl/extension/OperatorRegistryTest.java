package org.jsonquerydsl.extension;

import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.parse.spi.OperatorRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("extension")
class OperatorRegistryTest {

    @Test
    @DisplayName("Resolves operator symbols regardless of case and rejects duplicate registrations")
    void resolve_mixedCaseSymbol_returnsSameOperator() {
        OperatorRegistry registry = OperatorRegistry.withDefaults();
        FilterOperator equals = registry.resolve("eq");
        FilterOperator duplicate = new FilterOperator("EQ", OperatorArity.SCALAR);

        assertTrue(registry.contains("EQ"));
        assertFalse(registry.contains(null));
        assertFalse(registry.contains("custom"));
        assertSame(equals, registry.resolve("EQ"));
        assertEquals(OperatorArity.SCALAR, equals.arity());
        assertEquals(equals, duplicate);
        assertEquals(equals.hashCode(), duplicate.hashCode());
        assertNotEquals(equals, registry.resolve("in"));
        assertNotEquals(equals, "eq");
        assertEquals("eq", equals.toString());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> registry.register(duplicate));
        assertEquals("Operator \"EQ\" is already registered.", error.getMessage());
        assertSame(equals, registry.resolve("eq"));
    }

    @Test
    @DisplayName("Returns a read-only snapshot independent of later registrations")
    void snapshot_laterRegistration_keepsOriginalOperators() {
        OperatorRegistry registry = OperatorRegistry.withDefaults();
        OperatorRegistry snapshot = registry.snapshot();
        FilterOperator custom = new FilterOperator("custom", OperatorArity.NONE);

        assertThrows(UnsupportedOperationException.class, () -> snapshot.register(custom));
        registry.register(custom);

        assertFalse(snapshot.contains("custom"));
        assertSame(custom, registry.resolve("custom"));
        assertEquals("Unsupported operator \"null\".",
                assertThrows(IllegalArgumentException.class, () -> registry.resolve(null)).getMessage());
    }
}
