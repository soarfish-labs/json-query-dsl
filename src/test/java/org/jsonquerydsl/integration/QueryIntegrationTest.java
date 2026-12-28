package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.AnsiSqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.PredicateContributor;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class QueryIntegrationTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @ParameterizedTest
    @MethodSource("invalidSpecIdentifiers")
    @DisplayName("Rejects missing or blank identifiers in programmatic query fields")
    void compile_invalidSpecIdentifier_rejectWithPath(Consumer<QuerySpec> edit, String message) {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        edit.accept(spec);

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
    }

    private static Stream<Arguments> invalidSpecIdentifiers() {
        return Stream.of(
                invalidIdentifier(spec -> spec.setTable(null), "query is missing required field \"table\"."),
                invalidIdentifier(spec -> spec.setTable(" "), "query.table must not be blank."),
                invalidIdentifier(spec -> spec.setSelect(Arrays.asList("id", null)), "query.select[1] must be a string."),
                invalidIdentifier(spec -> spec.groupBy().add(" "), "query.groupBy[0] must not be blank."),
                invalidIdentifier(spec -> spec.metrics().add(null), "query.metrics[0] must be a string."),
                invalidIdentifier(spec -> spec.joins().add(null), "query.joins[0] must not be null."),
                invalidIdentifier(spec -> spec.joins().add(new JoinSpec(null, "p", null, null)),
                        "query.joins[0] is missing required field \"relation\"."),
                invalidIdentifier(spec -> spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, " ", null, null)),
                        "query.joins[0].alias must not be blank."),
                invalidIdentifier(spec -> spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, null, " ", null)),
                        "query.joins[0].from must not be blank."),
                invalidIdentifier(spec -> spec.orderBy().add(null), "query.orderBy[0] must not be null."),
                invalidIdentifier(spec -> spec.orderBy().add(new OrderSpec(null, false)),
                        "query.orderBy[0] is missing required field \"field\"."),
                invalidIdentifier(spec -> spec.orderBy().add(new OrderSpec(" ", false)),
                        "query.orderBy[0].field must not be blank.")
        );
    }

    private static Arguments invalidIdentifier(Consumer<QuerySpec> edit, String message) {
        return Arguments.of(edit, message);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    @DisplayName("Parsing and compilation report the same error for an invalid BETWEEN value count")
    void parseAndCompile_invalidBetweenValueCount_reportSameError(int count) {
        List<Object> bounds = Arrays.<Object>asList(18, 30, 40).subList(0, count);
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"not\",\"item\":{\"type\":\"compare\","
                + "\"field\":\"age\",\"op\":\"between\",\"values\":" + bounds + "}}}";
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(FilterNode.not(FilterNode.compareList("age", new FilterOperator("between", OperatorArity.LIST), bounds)));

        IllegalArgumentException parseError = assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl));
        IllegalArgumentException compileError = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));

        assertEquals("query.where.item requires exactly 2 values for operator \"between\" (got " + count + ").",
                parseError.getMessage());
        assertEquals(parseError.getMessage(), compileError.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"in", "not_in"})
    @DisplayName("Parsing and compilation reject empty membership lists at the condition path")
    void parseAndCompile_emptyMembershipList_reportSameError(String operator) {
        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"not\",\"item\":{\"type\":\"compare\","
                + "\"field\":\"age\",\"op\":\"" + operator + "\",\"values\":[]}}}";
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(FilterNode.not(FilterNode.compareList(
                "age", new FilterOperator(operator, OperatorArity.LIST), Collections.emptyList())));

        IllegalArgumentException parseError = assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl));
        IllegalArgumentException compileError = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));

        assertEquals("query.where.item.values must not be empty for operator \"" + operator + "\".",
                parseError.getMessage());
        assertEquals(parseError.getMessage(), compileError.getMessage());
    }

    @ParameterizedTest
    @MethodSource("invalidConditionTrees")
    @DisplayName("Rejects malformed conditions from JSON, QuerySpec, and contributors")
    void queryAndCompile_invalidConditionTrees_rejectWithPath(String condition, FilterNode tree, String errorSuffix) {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(tree);
        PredicateContributor contributor = (query, table) -> Collections.singletonList(tree);
        DslEngine withContributor = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(contributor)
                .build();

        String dsl = "{\"table\":\"customer\",\"where\":" + condition + "}";
        assertEquals("query.where" + errorSuffix,
                assertThrows(IllegalArgumentException.class, () -> engine.query(dsl)).getMessage());
        assertEquals("query.where" + errorSuffix,
                assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
        assertEquals("condition" + errorSuffix, assertThrows(IllegalArgumentException.class,
                () -> withContributor.query("{\"table\":\"customer\"}")).getMessage());
    }

    private static Stream<Arguments> invalidConditionTrees() {
        FilterOperator eq = new FilterOperator("eq", OperatorArity.SCALAR);
        FilterOperator isNull = new FilterOperator("is_null", OperatorArity.NONE);

        return Stream.of(
                Arguments.of("{\"type\":\"and\",\"items\":[]}", FilterNode.and(Collections.emptyList()),
                        ".items must be a non-empty array."),
                Arguments.of("{\"type\":\"not\",\"item\":{\"type\":\"or\",\"items\":[]}}",
                        FilterNode.not(FilterNode.or(Collections.emptyList())),
                        ".item.items must be a non-empty array."),
                Arguments.of("{\"type\":\"not\",\"item\":null}", FilterNode.not(null),
                        ".item must be an object."),
                Arguments.of("{\"type\":\"and\",\"items\":[null]}",
                        FilterNode.and(Collections.singletonList(null)),
                        ".items[0] must be a condition object (got null)."),
                Arguments.of("{\"type\":\"not\",\"item\":{\"type\":\"compare\",\"op\":\"eq\",\"value\":18}}",
                        FilterNode.not(FilterNode.compare(null, eq, 18)),
                        ".item is missing required field \"field\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\" \",\"op\":\"eq\",\"value\":18}",
                        FilterNode.compare(" ", eq, 18),
                        ".field must not be blank."),
                Arguments.of("{\"type\":\"exists\",\"relation\":null}", FilterNode.exists(null, null),
                        " is missing required field \"relation\"."),
                Arguments.of("{\"type\":\"exists\",\"relation\":\" \"}", FilterNode.exists(" ", null),
                        ".relation must not be blank."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"eq\",\"value\":null}",
                        FilterNode.compare("age", eq, null),
                        " requires \"value\" for operator \"eq\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"eq\"}",
                        FilterNode.compare("age", new FilterOperator("eq", OperatorArity.NONE), null),
                        " requires \"value\" for operator \"eq\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"eq\",\"values\":[18]}",
                        FilterNode.compareList("age", eq, Collections.singletonList(18)),
                        " requires a scalar \"value\" for operator \"eq\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"is_null\",\"values\":[]}",
                        FilterNode.compareList("age", isNull, Collections.emptyList()),
                        " must omit \"values\" for operator \"is_null\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"is_null\",\"value\":18}",
                        FilterNode.compare("age", isNull, 18),
                        " must omit \"value\" for operator \"is_null\"."),
                Arguments.of("{\"type\":\"compare\",\"field\":\"age\",\"op\":\"not_in\",\"values\":[18,null]}",
                        FilterNode.compareList("age", new FilterOperator("not_in", OperatorArity.LIST),
                                Arrays.asList(18, null)),
                        ".values[1] must not be null.")
        );
    }

    @Test
    @DisplayName("Binds programmatic JDBC values and a single membership operand")
    void compile_programmaticOperands_preservesJavaValues() {
        Timestamp cutoff = Timestamp.valueOf("2026-12-01 00:00:00");
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(FilterNode.and(Arrays.asList(
                FilterNode.compare("age", new FilterOperator("in", OperatorArity.LIST), 18),
                FilterNode.compare("createTime", new FilterOperator("gte", OperatorArity.SCALAR), cutoff)
        )));

        SqlPlan plan = engine.compile(spec);

        assertTrue(plan.sql().contains("t.age IN (?) AND t.create_time >= ?"));
        assertEquals(Arrays.asList(18, cutoff, 20, 0L), plan.parameters());
        assertEquals(Arrays.asList(18, cutoff), plan.countParameters());
    }

    @ParameterizedTest
    @ValueSource(strings = {"in", "not_in"})
    @DisplayName("Enforces the membership list limit in JSON, QuerySpec, and structured contributors")
    void parseAndCompile_membershipListAtOrAboveLimit_enforcesSameLimit(String operator) {
        String prefix = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\",\"field\":\"age\","
                + "\"op\":\"" + operator + "\",\"values\":";
        List<Object> allowedValues = Collections.nCopies(QuerySpec.MAX_IN_ITEMS, 18);

        assertEquals(allowedValues, engine.query(prefix + allowedValues + "}}").countParameters());

        List<Object> excessiveValues = Collections.nCopies(QuerySpec.MAX_IN_ITEMS + 1, 18);
        FilterNode condition = FilterNode.compareList(
                "age", new FilterOperator(operator, OperatorArity.LIST), excessiveValues);
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(condition);
        PredicateContributor contributor = (query, table) -> Collections.singletonList(condition);
        DslEngine withContributor = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(contributor)
                .build();

        String suffix = ".values must contain at most " + QuerySpec.MAX_IN_ITEMS
                + " items for operator \"" + operator + "\" (got " + excessiveValues.size() + ").";
        assertEquals("query.where" + suffix, assertThrows(IllegalArgumentException.class,
                () -> engine.parse(prefix + excessiveValues + "}}")).getMessage());
        assertEquals("query.where" + suffix,
                assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
        assertEquals("condition" + suffix, assertThrows(IllegalArgumentException.class,
                () -> withContributor.query("{\"table\":\"customer\"}")).getMessage());
    }

    @Test
    @DisplayName("Rejects an explicit select in a query with metrics")
    void parseAndCompile_selectWithMetrics_rejectsMixedProjection() {
        String dsl = "{\"table\":\"customer\",\"select\":[\"city\"],"
                + "\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"]}";
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setSelect(Collections.singletonList("city"));
        spec.setGroupBy(Collections.singletonList("city"));
        spec.setMetrics(Collections.singletonList("record_count"));

        String message = "query.select must be empty when query.metrics is specified. "
                + "Use query.groupBy to select grouping fields.";
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.parse(dsl)).getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
    }

    @Test
    @DisplayName("Rejects multiple WHERE children in a programmatic EXISTS condition")
    void compile_existsWithMultipleWhereChildren_rejectWithPath() {
        FilterOperator eq = new FilterOperator("eq", OperatorArity.SCALAR);
        FilterNode exists = FilterNode.exists(QuerySchemaFixture.RELATION, FilterNode.compare("amount", eq, 10));
        exists.children().add(FilterNode.compare("amount", eq, 99));
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(exists);

        assertEquals("query.where.where accepts at most one condition object.",
                assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
    }

    @Test
    @DisplayName("Accepts absent query predicates, an empty contribution, and EXISTS without a nested filter")
    void query_optionalConditions_compileNormally() {
        PredicateContributor contributor = (query, table) -> Collections.emptyList();
        DslEngine withContributor = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(contributor)
                .build();

        SqlPlan unfiltered = withContributor.query("{\"table\":\"customer\"}");
        SqlPlan exists = withContributor.query("{\"table\":\"customer\",\"where\":{\"type\":\"exists\","
                + "\"relation\":\"customer_purchases\"}}");

        assertEquals("SELECT COUNT(1) FROM customer t", unfiltered.countSql());
        assertTrue(exists.sql().contains("EXISTS (SELECT 1 FROM purchase t1 WHERE t1.customer_id = t.id)"));
    }

    @Test
    @DisplayName("Rejects EXISTS nested within a programmatic HAVING condition")
    void compile_existsWithinHaving_rejectWithPath() {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setGroupBy(Collections.singletonList("city"));
        spec.setMetrics(Collections.singletonList("record_count"));
        spec.setHaving(FilterNode.not(FilterNode.exists(QuerySchemaFixture.RELATION, null)));

        assertEquals("query.having.item can only use exists in a row filter.",
                assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
    }

    @Test
    @DisplayName("Parsing and compilation enforce the same join limit")
    void parseAndCompile_joinCountAtOrAboveLimit_enforceSameLimit() {
        StringJoiner jsonJoins = new StringJoiner(",");
        String jsonPrefix = "{\"table\":\"customer\",\"joins\":[";
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        for (int i = 1; i <= QuerySpec.MAX_JOINS; i++) {
            String alias = "p" + i;
            jsonJoins.add("{\"relation\":\"customer_purchases\",\"alias\":\"" + alias + "\"}");
            spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, alias, "root", "LEFT"));
        }

        SqlPlan plan = engine.compile(spec);
        assertTrue(plan.sql().contains("LEFT JOIN purchase t" + QuerySpec.MAX_JOINS + " ON "));
        assertEquals(plan.sql(), engine.query(jsonPrefix + jsonJoins + "]}").sql());

        jsonJoins.add("{\"relation\":\"customer_purchases\",\"alias\":\"extra\"}");
        spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, "extra", "root", "LEFT"));
        IllegalArgumentException parseError = assertThrows(
                IllegalArgumentException.class, () -> engine.parse(jsonPrefix + jsonJoins + "]}")
        );
        IllegalArgumentException compileError = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));

        assertEquals("joins must be an array with at most " + QuerySpec.MAX_JOINS + " entries.", parseError.getMessage());
        assertEquals(parseError.getMessage(), compileError.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "t1", "later"})
    @DisplayName("Both query entry points require from to name an earlier join reference")
    void queryAndCompile_unregisteredJoinSource_rejectsReference(String source) {
        String dsl = "{\"table\":\"customer\",\"joins\":["
                + "{\"relation\":\"customer_purchases\",\"alias\":\"p\"},"
                + "{\"relation\":\"customer_purchases\",\"from\":\"" + source + "\"},"
                + "{\"relation\":\"customer_purchases\",\"alias\":\"later\"}]}";
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, "p", null, null));
        spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, null, source, null));
        spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, "later", null, null));

        String message = "Join source \"" + source + "\" for relation \"customer_purchases\" was not found.";
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.query(dsl)).getMessage());
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.compile(spec)).getMessage());
    }

    @Test
    @DisplayName("Binds parameters in order in both queries for regional tenant order totals")
    void query_tenantOrderTotalsByRegion_bindsMainAndCountParametersInOrder() {
        QuerySchema schema = YamlQuerySchema.fromYaml(
                "tables:\n"
                        + "  - name: orders\n"
                        + "    alias: o\n"
                        + "    fields:\n"
                        + "      - {id: region, column: region, type: STRING}\n"
                        + "      - {id: tenantId, column: tenant_id, type: STRING}\n"
                        + "      - {id: status, column: status, type: STRING}\n"
                        + "      - {id: amount, column: amount, type: DECIMAL}\n"
        );
        FilterOperator equals = new FilterOperator("eq", OperatorArity.SCALAR);
        PredicateContributor tenantFilter = (spec, table) ->
                Collections.singletonList(FilterNode.compare("tenantId", equals, "tenant-42"));
        DslEngine engine = DslEngine.builder()
                .schema(schema)
                .dialect(new AggregateHavingDialect())
                .clauseContributor(tenantFilter)
                .metric(new MetricFunction() {
                    @Override
                    public boolean supports(String metric) {
                        return "total_amount".equals(metric);
                    }

                    @Override
                    public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
                        return "SUM(" + columns.columnRef("amount") + ")";
                    }
                })
                .build();

        String dsl = "{\"table\":\"orders\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"status\",\"op\":\"eq\",\"value\":\"PAID\"},"
                + "\"groupBy\":[\"region\"],\"metrics\":[\"total_amount\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"total_amount\",\"op\":\"gt\",\"value\":1000},"
                + "\"orderBy\":[\"total_amount DESC\",\"region ASC\"],\"pageNum\":3,\"pageSize\":5}";
        SqlPlan plan = engine.query(dsl);

        String groupedOrders = " FROM orders o WHERE (o.tenant_id = ?) AND (o.status = ?)"
                + " GROUP BY o.region HAVING (SUM(o.amount) > ?)";
        assertEquals(
                "SELECT o.region AS region, SUM(o.amount) AS total_amount" + groupedOrders
                        + " ORDER BY SUM(o.amount) DESC, region ASC LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("tenant-42", "PAID", 1000, 5, 10L), plan.parameters());
        assertEquals("SELECT COUNT(1) FROM (SELECT 1" + groupedOrders + ") dsl_cnt", plan.countSql());
        assertEquals(Arrays.asList("tenant-42", "PAID", 1000), plan.countParameters());
    }

    private static final class AggregateHavingDialect implements SqlDialect {

        private final SqlDialect ansi = new AnsiSqlDialect();

        @Override
        public String quote(String identifier) {
            return ansi.quote(identifier);
        }

        @Override
        public String paginationClause() {
            return ansi.paginationClause();
        }

        @Override
        public String countExpression() {
            return ansi.countExpression();
        }

        @Override
        public boolean havingUsesAggregateExpression() {
            return true;
        }
    }
}
