package org.jsonquerydsl.integration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.DslEngineBuilder;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("integration")
class QueryLimitsIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int AVAILABLE_FIELDS = 32;
    private static final List<String> RECORD_COUNT = Collections.singletonList("record_count");

    @ParameterizedTest(name = "{0} honors its default and engine-specific limit")
    @MethodSource("listLimits")
    void queryListAtAndAboveLimit_enforcesSameLimitAcrossEntryPoints(
            String key, int maximum, BiFunction<QueryLimits, Integer, QueryLimits> configure,
            BiConsumer<QuerySpec, List<String>> setItems) throws JsonProcessingException {
        DslEngineBuilder builder = builder();
        DslEngine original = builder.build();
        QueryLimits expandedLimits = configure.apply(QueryLimits.defaults(), maximum + 1);
        DslEngine expanded = builder.queryLimits(expandedLimits).build();
        Map<String, Object> atLimit = query(key, items(key, maximum));
        Map<String, Object> overLimit = query(key, items(key, maximum + 1));
        String atLimitJson = MAPPER.writeValueAsString(atLimit);
        String overLimitJson = MAPPER.writeValueAsString(overLimit);

        String expectedSql = original.query(atLimitJson).sql();
        assertEquals(expectedSql, original.compile(original.parse(atLimit)).sql());
        assertEquals(expectedSql, original.compile(spec(setItems, items(key, maximum))).sql());

        String message = "query." + key + " must contain at most " + maximum + " items (got " + (maximum + 1) + ").";
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> original.parse(overLimitJson)).getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> original.parse(overLimit)).getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class,
                () -> original.compile(spec(setItems, items(key, maximum + 1)))).getMessage());

        String expandedSql = expanded.query(overLimitJson).sql();
        assertEquals(expandedSql, expanded.compile(expanded.parse(overLimit)).sql());
        assertEquals(expandedSql, expanded.compile(spec(setItems, items(key, maximum + 1))).sql());

        assertThrows(IllegalArgumentException.class, () -> configure.apply(QueryLimits.defaults(), -1));
        DslEngine disabled = builder.queryLimits(configure.apply(QueryLimits.defaults(), 0)).build();
        assertEquals("query." + key + " must contain at most 0 items (got 1).",
                assertThrows(IllegalArgumentException.class, () -> disabled.parse(query(key, items(key, 1)))).getMessage());
    }

    @Test
    void limits_selectOverride_preservesOtherDefaults() {
        QueryLimits defaults = QueryLimits.defaults();
        QueryLimits configured = defaults.withMaxSelectFields(32);

        assertEquals(30, defaults.maxSelectFields());
        assertEquals(32, configured.maxSelectFields());
        assertEquals(10, configured.maxMetrics());
        assertEquals(10, configured.maxGroupBy());
        assertEquals(10, configured.maxOrderBy());
    }

    @Test
    void querySelectingAllReturnableFields_ignoresExplicitSelectLimit() {
        DslEngine engine = builder().queryLimits(QueryLimits.defaults().withMaxSelectFields(0)).build();
        String omitted = "{\"table\":\"customer\"}";
        String empty = "{\"table\":\"customer\",\"select\":[]}";

        assertEquals(AVAILABLE_FIELDS, engine.query(omitted).columns().size());
        assertEquals(engine.query(omitted).sql(), engine.query(empty).sql());
    }

    private static Stream<Arguments> listLimits() {
        return Stream.of(
                listLimit("select", 30, QueryLimits::withMaxSelectFields, QuerySpec::setSelect),
                listLimit("metrics", 10, QueryLimits::withMaxMetrics, QuerySpec::setMetrics),
                listLimit("groupBy", 10, QueryLimits::withMaxGroupBy, (spec, items) -> {
                    spec.setMetrics(RECORD_COUNT);
                    spec.setGroupBy(items);
                }),
                listLimit("orderBy", 10, QueryLimits::withMaxOrderBy, (spec, items) -> spec.setOrderBy(items.stream()
                        .map(field -> new OrderSpec(field, false))
                        .collect(Collectors.toList())))
        );
    }

    private static Arguments listLimit(String key, int limit, BiFunction<QueryLimits, Integer, QueryLimits> configure,
                                       BiConsumer<QuerySpec, List<String>> setItems) {
        return Arguments.of(key, limit, configure, setItems);
    }

    private static Map<String, Object> query(String key, List<String> items) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("table", "customer");
        query.put(key, items);
        if ("groupBy".equals(key)) {
            query.put("metrics", RECORD_COUNT);
        }
        return query;
    }

    private static QuerySpec spec(BiConsumer<QuerySpec, List<String>> setItems, List<String> items) {
        QuerySpec spec = new QuerySpec();
        spec.setTable("customer");
        setItems.accept(spec, items);
        return spec;
    }

    private static List<String> items(String key, int count) {
        String prefix = "metrics".equals(key) ? "count_distinct:field" : "field";
        return IntStream.rangeClosed(1, count).mapToObj(index -> prefix + index).collect(Collectors.toList());
    }

    private static DslEngineBuilder builder() {
        TableSchema table = new InMemoryTableSchema("customer", "t", items("select", AVAILABLE_FIELDS).stream()
                .map(field -> new InMemoryFieldSchema(field, field, FieldType.INTEGER, true, true))
                .collect(Collectors.toList()));
        return DslEngine.builder().schema(new InMemoryQuerySchema(
                Collections.singletonList(table), Collections.emptyList()));
    }
}
