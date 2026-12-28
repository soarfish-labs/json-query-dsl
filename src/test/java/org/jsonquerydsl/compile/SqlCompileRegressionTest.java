package org.jsonquerydsl.compile;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.ast.ResultColumn;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.jsonquerydsl.QuerySchemaFixture.CUSTOMER_DEFAULT_SELECT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证从 {@link QuerySpec} 编译得到的 {@link SqlPlan}，包括 SQL、参数绑定顺序和结果列。
 */
@Tag("compile")
class SqlCompileRegressionTest {

    private DslEngine engine;

    @BeforeEach
    void setUp() {
        QuerySchema schema = QuerySchemaFixture.build();
        this.engine = DslEngine.builder().schema(schema).build();
    }

    @Test
    @DisplayName("Projects the requested fields in order with qualified column references")
    void query_explicitSelection_projectsFieldsInOrder() {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"customerName\",\"age\"]}");

        assertEquals(
                "SELECT t.customer_name AS customerName, t.age AS age FROM customer t LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList(20, 0L), plan.parameters());
        assertEquals("SELECT COUNT(1) FROM customer t", plan.countSql());
        assertTrue(plan.countParameters().isEmpty());
        assertFalse(plan.aggregated());

        List<ResultColumn> columns = plan.columns();
        assertEquals(2, columns.size());
        assertEquals("customerName", columns.get(0).name());
        assertEquals("customerName", columns.get(0).field());
        assertFalse(columns.get(0).metric());
        assertEquals("customer", columns.get(0).sourceTable());
        assertEquals("customerName", columns.get(0).sourceField());
        assertEquals(FieldType.STRING, columns.get(0).type());
        assertEquals(FieldType.INTEGER, columns.get(1).type());
    }

    @Test
    @DisplayName("Projects returnable fields from the root table when select is omitted")
    void query_selectionOmitted_projectsReturnableRootFields() {
        SqlPlan plan = engine.query("{\"table\":\"customer\"}");

        assertEquals(CUSTOMER_DEFAULT_SELECT + " LIMIT ? OFFSET ?", plan.sql());
        assertEquals(6, plan.columns().size());
        assertEquals("customer", plan.columns().get(0).sourceTable());
        assertEquals("id", plan.columns().get(0).sourceField());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"table\":\"customer\"} | CITY",
            "{\"table\":\"customer\",\"select\":[\"city\",\"CITY\"]} | CITY",
            "{\"table\":\"customer\",\"select\":[\"city\",\"city\"]} | city",
            "{\"table\":\"customer\",\"groupBy\":[\"record_count\"],\"metrics\":[\"record_count\"]} | record_count"
    })
    @DisplayName("Rejects result column labels that are ambiguous even when JDBC ignores case")
    void query_duplicateResultLabels_rejectsProjection(String dsl, String duplicateLabel) {
        TableSchema table = new InMemoryTableSchema("customer", "c", Arrays.asList(
                new InMemoryFieldSchema("city", "city", FieldType.STRING, true, true),
                new InMemoryFieldSchema("CITY", "id", FieldType.INTEGER, true, true),
                new InMemoryFieldSchema("record_count", "age", FieldType.INTEGER, true, true)
        ));
        DslEngine engine = DslEngine.builder()
                .schema(new InMemoryQuerySchema(Collections.singletonList(table), Collections.emptyList()))
                .build();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));

        assertEquals("Result column label \"" + duplicateLabel + "\" is used more than once.", error.getMessage());
    }

    @Test
    @DisplayName("Groups the AND predicates and binds the BETWEEN bounds in order")
    void query_andWithBetween_groupsConditionsAndBindsValues() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"and\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"北京\"},"
                + "{\"type\":\"compare\",\"field\":\"age\",\"op\":\"between\",\"values\":[20,30]}"
                + "]}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " WHERE (t.city = ? AND t.age BETWEEN ? AND ?) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("北京", 20, 30, 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Groups IN and IS NOT NULL predicates joined by OR")
    void query_orWithInAndIsNotNull_rendersGroupedPredicates() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"or\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"city\",\"op\":\"in\",\"values\":[\"北京\",\"上海\"]},"
                + "{\"type\":\"compare\",\"field\":\"age\",\"op\":\"is_not_null\"}"
                + "]}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " WHERE (t.city IN (?, ?) OR t.age IS NOT NULL) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("北京", "上海", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Wraps the child predicate in NOT and binds its value")
    void query_notCondition_wrapsAndBindsChildPredicate() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"not\",\"item\":"
                + "{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"北京\"}}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " WHERE (NOT (t.city = ?)) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("北京", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Uses a LEFT JOIN by default and renders a generated SQL alias")
    void query_joinWithoutType_usesLeftJoinAndQualifiedFields() {
        String dsl = "{\"table\":\"customer\",\"select\":[\"customerName\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\"}],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"p.productName\",\"op\":\"eq\",\"value\":\"Notebook\"}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                "SELECT t.customer_name AS customerName "
                        + "FROM customer t LEFT JOIN purchase t1 ON t.id = t1.customer_id "
                        + "WHERE (t1.product_name = ?) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("Notebook", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Preserves the enum exception for an invalid join type")
    void query_invalidJoinType_preservesEnumException() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"joins\":["
                        + "{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"type\":\"CROSS\"}]}"));

        assertEquals("Invalid join type \"CROSS\" for relation \"customer_purchases\".", ex.getMessage());
        assertTrue(ex.getCause() instanceof IllegalArgumentException);
    }

    @Test
    @DisplayName("Rejects GROUP BY when no metrics are selected")
    void query_groupByWithoutMetrics_rejectsGrouping() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"groupBy\":[\"city\"]}"));

        assertEquals("A non-empty groupBy requires at least one metric.", error.getMessage());
    }

    @Test
    @DisplayName("Renders the grouped query and counts its results through a derived table")
    void query_groupedCountWithHavingAndOrderBy_rendersAggregateAndCountSql() {
        String dsl = "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":3},"
                + "\"orderBy\":[{\"field\":\"record_count\",\"direction\":\"DESC\"}]}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                "SELECT t.city AS city, COUNT(*) AS record_count FROM customer t "
                        + "GROUP BY t.city HAVING COUNT(*) > ? ORDER BY record_count DESC LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertTrue(plan.aggregated());
        assertEquals("customer", plan.columns().get(0).sourceTable());
        assertEquals("city", plan.columns().get(0).sourceField());
        ResultColumn metric = plan.columns().get(1);
        assertEquals("record_count", metric.name());
        assertTrue(metric.metric());
        assertEquals(FieldType.DECIMAL, metric.type());
        assertNull(metric.field());
        assertNull(metric.sourceTable());
        assertEquals(Arrays.asList(3, 20, 0L), plan.parameters());
        assertEquals(
                "SELECT COUNT(1) FROM (SELECT 1 FROM customer t GROUP BY t.city HAVING COUNT(*) > ?) dsl_cnt",
                plan.countSql()
        );
        assertEquals(Arrays.asList(3), plan.countParameters());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"groupBy\":[\"city\"],"})
    @DisplayName("Rejects ordering aggregates by an ungrouped field")
    void query_aggregateOrderByUngroupedField_rejectsReference(String grouping) {
        String dsl = "{\"table\":\"customer\"," + grouping
                + "\"metrics\":[\"record_count\"],\"orderBy\":[\"age\"]}";

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));

        assertEquals(
                "orderBy can only reference a selected metric or grouping field in an aggregate query (got \"age\").",
                error.getMessage()
        );
    }

    @Test
    @DisplayName("Allows ordering by a qualified reference to a grouped field")
    void query_aggregateOrderByQualifiedGroupingField_usesResolvedColumn() {
        String dsl = "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
                + "\"orderBy\":[\"t.city DESC\"]}";

        assertEquals(
                "SELECT t.city AS city, COUNT(*) AS record_count FROM customer t "
                        + "GROUP BY t.city ORDER BY t.city DESC LIMIT ? OFFSET ?",
                engine.query(dsl).sql()
        );
    }

    @Test
    @DisplayName("Renders COUNT(DISTINCT ...) for the requested field")
    void query_countDistinctMetric_rendersDistinctCount() {
        String dsl = "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"count_distinct:customerName\"]}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                "SELECT t.city AS city, COUNT(DISTINCT t.customer_name) AS \"count_distinct:customerName\" "
                        + "FROM customer t GROUP BY t.city LIMIT ? OFFSET ?",
                plan.sql()
        );
    }

    @Test
    @DisplayName("Renders a correlated EXISTS subquery and binds the inner filter value")
    void query_existsWithFilter_rendersCorrelatedSubquery() {
        String dsl = "{\"table\":\"customer\",\"select\":[\"customerName\"],"
                + "\"where\":{\"type\":\"exists\",\"relation\":\"customer_purchases\",\"where\":"
                + "{\"type\":\"compare\",\"field\":\"amount\",\"op\":\"gt\",\"value\":100}}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals(
                "SELECT t.customer_name AS customerName FROM customer t WHERE (EXISTS ("
                        + "SELECT 1 FROM purchase t1 "
                        + "WHERE t1.customer_id = t.id "
                        + "AND (t1.amount > ?))) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList(100, 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Caps the page size at the maximum and reports the truncation")
    void query_pageSizeAboveLimit_capsPageSize() {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"pageSize\":500}");

        assertEquals(Arrays.asList(200, 0L), plan.parameters());
        assertEquals("每页条数超过上限，已截断为 200", plan.pageNote());
        assertEquals(200, plan.pageSize());
        assertEquals(1, plan.pageNum());
    }

    @Test
    @DisplayName("Omits the count statement and bindings while retaining WHERE and HAVING bindings")
    void query_countModeNone_omitsCountStatementAndBindings() {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"countMode\":\"NONE\",\"metrics\":[\"record_count\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":0}}");

        assertNull(plan.countSql());
        assertTrue(plan.countParameters().isEmpty());
        assertEquals(Arrays.asList(18, 0, 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Reports the missing table by name")
    void query_unknownTable_reportsMissingTable() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"nope\"}")
        );
        assertEquals("Table \"nope\" was not found.", ex.getMessage());
    }

    @Test
    @DisplayName("Reports the unknown field with its table alias")
    void query_unknownField_reportsQualifiedFieldName() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"select\":[\"nope\"]}")
        );
        assertEquals("Field \"t.nope\" was not found.", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects filters on fields marked as non-queryable")
    void query_filterOnNonQueryableField_rejectsField() {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"remark\",\"op\":\"eq\",\"value\":\"x\"}}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query(dsl)
        );
        assertEquals("Field \"t.remark\" is unavailable for filtering, grouping, or sorting.", ex.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"select\":[\"id\",\"remark\"]"})
    @DisplayName("Rejects sorting on non-queryable fields regardless of projection")
    void query_sortOnNonQueryableField_rejectsField(String projection) {
        String dsl = "{\"table\":\"customer\"" + projection + ",\"orderBy\":[\"remark\"]}";

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));

        assertEquals("Field \"t.remark\" is unavailable for filtering, grouping, or sorting.", error.getMessage());
    }

    @Test
    @DisplayName("Rejects HAVING on a JSON row query")
    void query_havingWithoutMetrics_rejectsCondition() {
        String dsl = "{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"gt\",\"value\":3}}";
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));

        assertEquals("having requires at least one metric.", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects HAVING on a programmatic row query")
    void compile_havingWithoutMetrics_rejectsCondition() {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.select().add("id");
        spec.setHaving(FilterNode.compare("id", new FilterOperator("gt", OperatorArity.SCALAR), 3));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));

        assertEquals("having requires at least one metric.", ex.getMessage());
    }

    @Test
    @DisplayName("Applies HAVING to an aggregate without grouping")
    void query_havingOnUngroupedAggregate_appliesCondition() {
        String dsl = "{\"table\":\"customer\",\"metrics\":[\"record_count\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":3}}";
        SqlPlan plan = engine.query(dsl);

        assertEquals("SELECT COUNT(*) AS record_count FROM customer t HAVING COUNT(*) > ? LIMIT ? OFFSET ?",
                plan.sql());
        assertEquals("SELECT COUNT(1) FROM (SELECT COUNT(1) FROM customer t HAVING COUNT(*) > ?) dsl_cnt",
                plan.countSql());
        assertEquals(Arrays.asList(3, 20, 0L), plan.parameters());
        assertEquals(Arrays.asList(3), plan.countParameters());
    }

    @Test
    @DisplayName("Rejects HAVING references outside the selected metrics and grouping fields")
    void query_havingOnNonOutputField_rejectsReference() {
        String dsl = "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gt\",\"value\":1}}";
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> engine.query(dsl)
        );
        assertEquals("having can only reference a selected metric or grouping field (got \"age\").", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects a nested EXISTS in HAVING")
    void query_aggregateHavingWithNestedExists_reportsConditionPath() {
        String dsl = "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
                + "\"having\":{\"type\":\"and\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":1},"
                + "{\"type\":\"not\",\"item\":{\"type\":\"exists\",\"relation\":\"customer_purchases\"}}]}}";

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(dsl));

        assertEquals("query.having.items[1].item can only use exists in a row filter.", error.getMessage());
    }

    @Test
    @DisplayName("Rejects a structured condition tree above the maximum depth")
    void compile_conditionTreeAboveDepthLimit_rejectsCondition() {
        FilterNode condition = FilterNode.compare("age", new FilterOperator("eq", OperatorArity.SCALAR), 18);
        for (int depth = 1; depth < QuerySpec.MAX_DEPTH; depth++) {
            condition = FilterNode.not(condition);
        }
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(condition);

        assertEquals(Arrays.asList(18, 20, 0L), engine.compile(spec).parameters());

        spec.setWhere(FilterNode.not(condition));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));
        assertTrue(error.getMessage().endsWith("exceeds the maximum condition depth of " + QuerySpec.MAX_DEPTH + "."));
    }
}
