package org.jsonquerydsl.parse;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.QuerySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("parse")
class FilterParseTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @Test
    @DisplayName("Rejects comparisons using an unsupported operator")
    void parse_unknownOperator_rejectsComparison() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"age\",\"op\":\"contains\",\"value\":1}}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse(dsl)
        );
        assertEquals("Unsupported operator \"contains\".", ex.getMessage());
    }

    @Test
    @DisplayName("Requires an AND group to contain at least one item")
    void parse_emptyAndGroup_requiresNonEmptyItems() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"and\",\"items\":[]}}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse(dsl)
        );
        assertEquals("query.where.items must be a non-empty array.", ex.getMessage());
    }

    @Test
    @DisplayName("Requires a values array for a list operator given a scalar value")
    void parse_listOperatorWithScalarValue_requiresValuesArray() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"city\",\"op\":\"in\",\"value\":\"北京\"}}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse(dsl)
        );
        assertEquals("query.where requires \"values\" for operator \"in\". Omit \"value\".", ex.getMessage());
    }

    @Test
    @DisplayName("Reports the maximum depth when a filter is nested too deeply")
    void parse_filterNestingAboveLimit_reportsDepthLimit() {
        String dsl = "{\"table\":\"customer\",\"where\":" + nestedAnd(QuerySpec.MAX_DEPTH + 3) + "}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.parse(dsl)
        );
        assertTrue(ex.getMessage().contains("maximum condition depth"), () -> "actual=" + ex.getMessage());
    }

    @Test
    @DisplayName("Preserves strings, integer types, and decimal precision in comparison values")
    void parse_listOfScalars_preservesTypesAndPrecision() {
        FilterNode where = engine.parse("{\"table\":\"customer\",\"where\":{\"type\":\"COMPARE\","
                + "\"field\":\"age\",\"op\":\"IN\",\"values\":[\" 18 \",18,2147483648,9223372036854775808,"
                + "0.1234567890123456789]}}").where();

        assertEquals(FilterNode.Kind.COMPARE, where.kind());
        assertEquals("in", where.operator().symbol());
        assertEquals(Arrays.asList(" 18 ", 18, 2147483648L, new BigInteger("9223372036854775808"),
                new BigDecimal("0.1234567890123456789")), where.values());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "[] | query.where must be a condition object (got array).",
            "{\"type\":\"xor\"} | query.where has unsupported condition type \"xor\".",
            "{\"type\":\"or\"} | query.where.items must be a non-empty array.",
            "{\"type\":\"or\",\"items\":null} | query.where.items must be a non-empty array.",
            "{\"type\":\"and\",\"items\":1} | query.where.items must be a non-empty array.",
            "{\"type\":\"and\",\"items\":[null]} | query.where.items[0] must be a condition object (got null).",
            "{\"type\":\"not\"} | query.where.item must be an object.",
            "{\"type\":\"not\",\"item\":null} | query.where.item must be an object.",
            "{\"type\":\"not\",\"item\":[]} | query.where.item must be an object."
    })
    @DisplayName("Reports the path of a malformed condition node")
    void parse_invalidConditionShape_reportsConditionPath(String where, String message) {
        String dsl = "{\"table\":\"customer\",\"where\":" + where + "}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"op\":\"in\" | query.where.values must be an array for operator \"in\".",
            "\"op\":\"in\",\"values\":\"x\" | query.where.values must be an array for operator \"in\".",
            "\"op\":\"eq\",\"values\":[5] | query.where requires a scalar \"value\" for operator \"eq\".",
            "\"op\":\"is_null\",\"values\":[5] | query.where must omit \"values\" for operator \"is_null\".",
            "\"op\":\"is_null\",\"value\":null | query.where must omit \"value\" for operator \"is_null\".",
            "\"op\":\"eq\" | query.where requires \"value\" for operator \"eq\".",
            "\"op\":\"eq\",\"value\":null | query.where requires \"value\" for operator \"eq\".",
            "\"op\":\"eq\",\"value\":true | query.where.value must be a string or number (got boolean).",
            "\"op\":\"in\",\"values\":[10,null] | query.where.values[1] must not be null."
    })
    @DisplayName("Validates value and values against the operator's expected operands")
    void parse_invalidOperatorOperands_reportsRequiredValueShape(String operator, String message) {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\",\"field\":\"age\"," + operator + "}}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
    }

    /**
     * 生成包含 {@code levels} 层 {@code and} 和一个比较条件的 JSON。
     */
    private static String nestedAnd(int levels) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < levels; i++) {
            sb.append("{\"type\":\"and\",\"items\":[");
        }
        sb.append("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"eq\",\"value\":1}");
        for (int i = 0; i < levels; i++) {
            sb.append("]}");
        }
        return sb.toString();
    }
}
