package org.jsonquerydsl.parse;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QuerySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 DSL 文本解析后的 {@link QuerySpec}，覆盖结构、默认值、取值校验和错误文案。
 */
@Tag("parse")
class DslParseRegressionTest {

    private DslEngine engine;

    @BeforeEach
    void setUp() {
        this.engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();
    }

    @Test
    @DisplayName("Parses the table, projections, joins, sorting, and pagination")
    void parse_explicitQueryOptions_populatesQuerySpec() {
        String dsl = "{"
                + "\"table\":\"customer\","
                + "\"select\":[\"customerName\",\"age\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\"}],"
                + "\"orderBy\":[\"age DESC\",{\"field\":\"city\",\"direction\":\"ASC\"}],"
                + "\"pageNum\":3,\"pageSize\":50"
                + "}";
        QuerySpec spec = engine.parse(dsl);

        assertEquals("customer", spec.table());
        assertEquals(Arrays.asList("customerName", "age"), spec.select());
        assertEquals(3, spec.pageNum());
        assertEquals(50, spec.pageSize());
        assertEquals("EXACT", spec.countMode());

        JoinSpec join = spec.joins().get(0);
        assertEquals("customer_purchases", join.relation());
        assertEquals("p", join.alias());
        assertEquals("root", join.from());
        assertEquals("LEFT", join.type());

        assertEquals(2, spec.orderBy().size());
        OrderSpec shorthand = spec.orderBy().get(0);
        assertEquals("age", shorthand.field());
        assertTrue(shorthand.desc());
        OrderSpec objectForm = spec.orderBy().get(1);
        assertEquals("city", objectForm.field());
        assertFalse(objectForm.desc());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"alias\":null"})
    @DisplayName("Uses the relation ID when the join alias is missing or null")
    void parse_optionalJoinAlias_usesRelationId(String aliasProperty) {
        QuerySpec spec = engine.parse("{\"table\":\"customer\",\"joins\":[{\"relation\":\"customer_purchases\""
                + aliasProperty + "}]}");

        assertEquals(QuerySchemaFixture.RELATION, spec.joins().get(0).alias());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"table\":\"customer\"}",
            "{\"table\":\"customer\",\"select\":null,\"groupBy\":null,\"metrics\":null,\"orderBy\":null,"
                    + "\"where\":null,\"having\":null,\"pageNum\":null,\"pageSize\":null}"
    })
    @DisplayName("Applies defaults when optional fields are missing or null")
    void parse_optionalFieldsMissingOrNull_appliesDefaults(String dsl) {
        QuerySpec spec = engine.parse(dsl);

        assertNull(spec.pageNum());
        assertNull(spec.pageSize());
        assertTrue(spec.select().isEmpty());
        assertTrue(spec.joins().isEmpty());
        assertTrue(spec.groupBy().isEmpty());
        assertTrue(spec.metrics().isEmpty());
        assertTrue(spec.orderBy().isEmpty());
        assertNull(spec.where());
        assertNull(spec.having());
        assertEquals(1, spec.pageWindow().pageNum());
        assertEquals(20, spec.pageWindow().pageSize());
    }

    @Test
    @DisplayName("Trims the table name in a query supplied as a map")
    void parse_mapInput_trimsTableName() {
        Map<String, Object> query = Collections.singletonMap("table", " customer ");

        assertEquals("customer", engine.parse(query).table());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t\n "})
    @DisplayName("Rejects null, empty, and blank query text")
    void parse_nullOrBlankText_requiresQueryDefinition(String dsl) {
        assertEquals("A query definition is required.",
                assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    @Test
    @DisplayName("Rejects a null query map")
    void parse_nullQueryMap_requiresQueryDefinition() {
        Map<String, Object> query = null;

        assertEquals("A query definition is required.",
                assertThrows(IllegalArgumentException.class, () -> engine.parse(query)).getMessage());
    }

    @Test
    @DisplayName("Accepts the maximum query length and rejects longer input")
    void parse_queryTextAtOrAboveLengthLimit_enforcesMaximumLength() {
        String emptyTable = "{\"table\":\"\"}";
        String table = String.join("", Collections.nCopies(QuerySpec.MAX_DSL_LENGTH - emptyTable.length(), "x"));
        String dsl = "{\"table\":\"" + table + "\"}";

        assertEquals(table, engine.parse(dsl).table());
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"" + table + "x\"}"));
        assertEquals("The query exceeds the maximum length of " + QuerySpec.MAX_DSL_LENGTH
                + " characters (got " + (QuerySpec.MAX_DSL_LENGTH + 1) + ").", error.getMessage());
    }

    @Test
    @DisplayName("Normalizes lowercase count modes to uppercase")
    void parse_lowercaseCountMode_normalizesToUppercase() {
        QuerySpec spec = engine.parse("{\"table\":\"customer\",\"countMode\":\"none\"}");

        assertEquals("NONE", spec.countMode());
    }

    @Test
    @DisplayName("Reports the allowed count modes when the requested mode is invalid")
    void parse_unsupportedCountMode_reportsAllowedModes() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"customer\",\"countMode\":\"FUZZY\"}")
        );
        assertEquals("countMode must be EXACT or NONE.", ex.getMessage());
    }

    @Test
    @DisplayName("Reports that the table field is required")
    void parse_missingTableField_reportsRequiredField() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse("{\"select\":[\"age\"]}")
        );
        assertEquals("query is missing required field \"table\".", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects dataset as an unknown root key")
    void parse_unknownDatasetKey_rejectsUnsupportedKey() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"customer\",\"dataset\":\"customer_archive\"}")
        );
        assertTrue(ex.getMessage().contains("dataset"));
        assertTrue(ex.getMessage().contains("Allowed keys"));
    }

    @Test
    @DisplayName("Reports that the query root must be an object when given an array")
    void parse_arrayRoot_reportsExpectedObject() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse("[1,2,3]")
        );
        assertEquals("The query definition must be a JSON object (got array).", ex.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"table\":", "{\"table\":\"a\",\"table\":\"b\"}", "{\"table\":\"a\"} {}"})
    @DisplayName("Preserves the Jackson exception for malformed JSON, duplicate keys, and trailing input")
    void parse_malformedJson_preservesJacksonException(String dsl) {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> engine.parse(dsl));

        assertTrue(ex.getMessage().startsWith("Invalid query JSON:"));
        assertTrue(ex.getCause() instanceof JsonProcessingException);
    }

    @Test
    @DisplayName("Preserves the Jackson exception when a query map cannot be serialized")
    void parse_unserializableQueryMap_preservesJacksonException() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> engine.parse(Collections.singletonMap("table", new Object())));

        assertEquals("Could not serialize the query as JSON.", ex.getMessage());
        assertTrue(ex.getCause() instanceof JsonProcessingException);
    }

    @Test
    @DisplayName("Rejects unsupported sort directions")
    void parse_invalidSortDirection_throwsIllegalArgumentException() {
        String dsl = "{\"table\":\"customer\",\"orderBy\":[{\"field\":\"age\",\"direction\":\"sideways\"}]}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse(dsl)
        );
        assertEquals("query.orderBy[0].direction must be ASC or DESC (got \"sideways\").", ex.getMessage());
    }

    @Test
    @DisplayName("Defaults to ascending order when the sort direction is missing or null")
    void parse_sortDirectionMissingOrNull_defaultsToAscending() {
        QuerySpec spec = engine.parse("{\"table\":\"customer\",\"orderBy\":["
                + "\" age \",{\"field\":\" city \"},{\"field\":\"id\",\"direction\":null}]}");
        List<OrderSpec> orders = spec.orderBy();

        assertEquals(Arrays.asList("age", "city", "id"),
                orders.stream().map(OrderSpec::field).collect(Collectors.toList()));
        assertTrue(orders.stream().noneMatch(OrderSpec::desc));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "null | The query definition must be a JSON object (got null).",
            "{\"table\":null} | query is missing required field \"table\".",
            "{\"table\":12} | query.table must be a string (got number).",
            "{\"table\":\" \"} | query.table must not be blank."
    })
    @DisplayName("Reports invalid query roots and invalid table names")
    void parse_invalidQueryRootOrTable_reportsSpecificError(String dsl, String message) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"select\":\"age\" | select must be an array of strings (got string).",
            "\"select\":[\"age\",null] | select[1] must be a string.",
            "\"groupBy\":[{}] | groupBy[0] must be a string.",
            "\"metrics\":[\" \"] | metrics[0] must not be blank.",
            "\"joins\":[\"purchase\"] | Each join must be a JSON object.",
            "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\" \"}] | joins.alias must not be blank.",
            "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":1}] | joins.alias must be a string (got number).",
            "\"pageNum\":2147483648 | pageNum must be a 32-bit integer (got 2147483648).",
            "\"pageSize\":1.5 | pageSize must be a 32-bit integer (got 1.5).",
            "\"pageSize\":0 | pageSize must be a positive integer (got 0)."
    })
    @DisplayName("Reports invalid types and values for query attributes")
    void parse_invalidQueryAttributes_reportsSpecificError(String attribute, String message) {
        String dsl = "{\"table\":\"customer\"," + attribute + "}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    @Test
    @DisplayName("Requires joins to be an array")
    void parse_nonArrayJoins_reportsArrayRequirement() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"customer\",\"joins\":{}}"));

        assertEquals("joins must be an array with at most " + QuerySpec.MAX_JOINS + " entries.", error.getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{} | orderBy must be an array.",
            "[null] | query.orderBy[0] must not be null.",
            "[false] | query.orderBy[0] must be a string or object (got boolean).",
            "[\" \"] | query.orderBy[0] must not be blank.",
            "[\"age DESC NULLS\"] | query.orderBy[0] has invalid sort expression \"age DESC NULLS\".",
            "[{\"field\":\"age\",\"direction\":true}] | query.orderBy[0].direction must be a string (got boolean).",
            "[{\"field\":\"age\",\"direction\":\" \"}] | query.orderBy[0].direction must not be blank."
    })
    @DisplayName("Reports where orderBy syntax is invalid")
    void parse_invalidSortSyntax_reportsSortLocation(String orderBy, String message) {
        String dsl = "{\"table\":\"customer\",\"orderBy\":" + orderBy + "}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    @Test
    @DisplayName("Parses a query for a table absent from the schema")
    void parse_tableAbsentFromSchema_returnsQuerySpec() {
        QuerySpec spec = engine.parse("{\"table\":\"not_in_schema\",\"select\":[\"whatever\"]}");

        assertEquals("not_in_schema", spec.table());
        assertEquals(Arrays.asList("whatever"), spec.select());
        assertEquals("EXACT", spec.countMode());
    }
}
