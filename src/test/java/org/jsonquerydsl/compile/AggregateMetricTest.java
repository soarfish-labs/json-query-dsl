package org.jsonquerydsl.compile;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.MetricRegistry;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("compile")
class AggregateMetricTest {

    @ParameterizedTest
    @EnumSource(value = FieldType.class, names = {"INTEGER", "DECIMAL"})
    void sumAndAverageHaveDecimalResultTypes(FieldType type) {
        SqlPlan plan = engine(type).query("{\"table\":\"sample\",\"metrics\":[\"sum:x\",\"avg:x\"]}");

        assertEquals("SELECT SUM(s.val) AS \"sum:x\", AVG(s.val) AS \"avg:x\" FROM sample s LIMIT ? OFFSET ?",
                plan.sql());
        assertEquals(FieldType.DECIMAL, plan.columns().get(0).type());
        assertEquals(FieldType.DECIMAL, plan.columns().get(1).type());
    }

    @ParameterizedTest
    @EnumSource(value = FieldType.class, names = {"INTEGER", "DECIMAL", "STRING", "DATE", "TIMESTAMP"})
    void extremaPreserveSourceType(FieldType type) {
        SqlPlan plan = engine(type).query("{\"table\":\"sample\",\"metrics\":[\"min:x\",\"max:x\"]}");

        assertEquals("SELECT MIN(s.val) AS \"min:x\", MAX(s.val) AS \"max:x\" FROM sample s LIMIT ? OFFSET ?",
                plan.sql());
        assertEquals(type, plan.columns().get(0).type());
        assertEquals(type, plan.columns().get(1).type());
    }

    @ParameterizedTest
    @CsvSource({
            "sum,STRING", "sum,DATE", "sum,TIMESTAMP", "sum,BOOLEAN",
            "avg,STRING", "avg,DATE", "avg,TIMESTAMP", "avg,BOOLEAN",
            "min,BOOLEAN", "max,BOOLEAN"
    })
    void rejectsIncompatibleTypesAtCompilation(String function, FieldType type) {
        DslEngine engine = engine(type);
        QuerySpec spec = engine.parse("{\"table\":\"sample\",\"metrics\":[\"" + function + ":x\"]}");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));
        assertTrue(error.getMessage().startsWith(
                "Metric \"" + function + ":x\" does not support field type " + type + "."));
    }

    @Test
    void rejectsMissingTypeFromProgrammaticSchema() {
        DslEngine engine = engine(null);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"sample\",\"metrics\":[\"max:x\"]}"));

        assertTrue(error.getMessage().contains("Field \"x\" has invalid type \"missing\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sum", "avg", "min", "max"})
    void newMetricsCannotProjectNonReturnableFields(String function) {
        DslEngine engine = engine(FieldType.INTEGER, false);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"sample\",\"metrics\":[\"" + function + ":x\"]}"));

        assertEquals("Field \"x\" is unavailable for projection.", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "record_count:", "record_count:id", "count_distinct", "count_distinct:",
            "sum", "avg:", "min:", "max:", "sum_other:x"
    })
    void rejectsMalformedMetricTokens(String metric) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> MetricRegistry.withDefaults().resolve(metric));
        assertEquals("Unsupported metric \"" + metric + "\".", error.getMessage());
    }

    @Test
    void resolvesMetricFieldsInsideTheRequestedJoin() {
        DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();
        String query = "{\"table\":\"customer\",\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\"}],"
                + "\"metrics\":[\"sum:p.age\"]}";

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(query));
        assertEquals("Field \"p.age\" was not found.", error.getMessage());
    }

    @Test
    void untypedColumnResolverSupportsBothCountMetrics() {
        MetricRegistry registry = MetricRegistry.withDefaults();
        ColumnResolver resolver = id -> "t." + id;
        AnsiSqlDialect dialect = new AnsiSqlDialect();

        assertEquals("COUNT(*)", registry.render("record_count", resolver, dialect));
        assertEquals("COUNT(DISTINCT t.id)", registry.render("count_distinct:id", resolver, dialect));
        assertEquals(FieldType.DECIMAL, registry.resolve("record_count").resultType("record_count", resolver));
        assertEquals(FieldType.DECIMAL,
                registry.resolve("count_distinct:id").resultType("count_distinct:id", resolver));
        assertThrows(IllegalArgumentException.class, () -> registry.render("avg:id", resolver, dialect));
    }

    private static DslEngine engine(FieldType type) {
        return engine(type, true);
    }

    private static DslEngine engine(FieldType type, boolean returnable) {
        InMemoryFieldSchema field = new InMemoryFieldSchema("x", "val", type, true, returnable);
        InMemoryTableSchema table = new InMemoryTableSchema("sample", "s", Collections.singletonList(field));
        return DslEngine.builder()
                .schema(new InMemoryQuerySchema(Collections.singletonList(table), Collections.emptyList()))
                .build();
    }
}
