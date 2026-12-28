package org.jsonquerydsl.extension;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.DslEngineBuilder;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.ClauseContributor;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.CompileInterceptor;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.compile.spi.PredicateContributor;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.parse.spi.ParseInterceptor;
import org.jsonquerydsl.schema.TableSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.jsonquerydsl.QuerySchemaFixture.CUSTOMER_DEFAULT_SELECT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证自定义指标、强制条件、解析和编译拦截、未知键策略及自定义运算符渲染。
 */
@Tag("extension")
class ExtensionPointRegressionTest {

    @Test
    @DisplayName("Renders the expression for a registered custom metric")
    void query_registeredCustomMetric_rendersMetricExpression() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .metric(new MetricFunction() {
                    @Override
                    public boolean supports(String metric) {
                        return "avg_age".equals(metric);
                    }

                    @Override
                    public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
                        return "AVG(" + columns.columnRef("age") + ")";
                    }
                })
                .build();

        SqlPlan plan = engine.query(
                "{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"avg_age\"]}"
        );

        assertTrue(plan.sql().contains("AVG(t.age) AS avg_age"));
    }

    @Test
    @DisplayName("Isolates late metric registrations and gives built-in metrics priority")
    void build_metricRegisteredLater_keepsRegistrySnapshot() {
        DslEngineBuilder builder = DslEngine.builder().schema(QuerySchemaFixture.build());
        DslEngine existing = builder.build();

        builder.metric(new MetricFunction() {
            @Override
            public boolean supports(String metric) {
                return "late_count".equals(metric) || "record_count".equals(metric);
            }

            @Override
            public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
                return "COUNT(1)";
            }
        });
        DslEngine updated = builder.build();

        String dsl = "{\"table\":\"customer\",\"metrics\":[\"record_count\",\"late_count\"]}";
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> existing.query(dsl));
        assertEquals("Unsupported metric \"late_count\".", error.getMessage());
        assertEquals(
                "SELECT COUNT(*) AS record_count, COUNT(1) AS late_count FROM customer t LIMIT ? OFFSET ?",
                updated.query(dsl).sql()
        );
    }

    @Test
    @DisplayName("Places the contributed predicate and its parameters before the user filter")
    void query_clauseContributor_placesForcedPredicateFirst() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(new ClauseContributor() {
                    @Override
                    public String contributeWhere(QuerySpec spec, TableSchema table, CompileContext ctx) {
                        return "t.age >= " + ctx.bind(18);
                    }
                })
                .build();

        SqlPlan plan = engine.query(
                "{\"table\":\"customer\",\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"北京\"}}"
        );

        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " WHERE (t.age >= ?) AND (t.city = ?) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList(18, "北京", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Preserves Boolean grouping and parameter order for contributed predicates")
    void query_structuredPredicate_preservesGroupingAndBindingOrder() {
        FilterOperator equals = new FilterOperator("eq", OperatorArity.SCALAR);
        FilterNode cities = FilterNode.or(Arrays.asList(
                FilterNode.compare("city", equals, "北京"),
                FilterNode.compare("city", equals, "上海")
        ));
        FilterNode minimumAge = FilterNode.compare("age", new FilterOperator("gte", OperatorArity.SCALAR), 18);
        PredicateContributor contributor = (spec, table) ->
                Collections.singletonList(FilterNode.and(Arrays.asList(cities, minimumAge)));
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(contributor)
                .build();

        SqlPlan plan = engine.query("{\"table\":\"customer\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"lte\",\"value\":65}}");

        String where = " WHERE ((t.city = ? OR t.city = ?) AND t.age >= ?) AND (t.age <= ?)";
        assertEquals(CUSTOMER_DEFAULT_SELECT + where + " LIMIT ? OFFSET ?", plan.sql());
        assertEquals("SELECT COUNT(1) FROM customer t" + where, plan.countSql());
        assertEquals(Arrays.asList("北京", "上海", 18, 65, 20, 0L), plan.parameters());
        assertEquals(Arrays.asList("北京", "上海", 18, 65), plan.countParameters());
    }

    @Test
    @DisplayName("Rejects an empty membership list from a structured predicate contributor")
    void query_structuredPredicate_rejectsEmptyMembershipList() {
        FilterNode predicate = FilterNode.compareList(
                "age", new FilterOperator("in", OperatorArity.LIST), Collections.emptyList());
        PredicateContributor contributor = (spec, table) -> Collections.singletonList(predicate);
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor(contributor)
                .build();

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> engine.query("{\"table\":\"customer\"}"));

        assertEquals("condition.values must not be empty for operator \"in\".", error.getMessage());
    }

    @Test
    @DisplayName("Applies the page size supplied by the afterParse interceptor")
    void query_afterParseInterceptor_appliesDefaultPageSize() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .parseInterceptor(new ParseInterceptor() {
                    @Override
                    public void afterParse(QuerySpec spec) {
                        if (spec.pageSize() == null) {
                            spec.setPageSize(7);
                        }
                    }
                })
                .build();

        SqlPlan plan = engine.query("{\"table\":\"customer\"}");

        assertEquals(Arrays.asList(7, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Enforces the configured list limit after parse and compile interceptors")
    void queryLimits_applyToListsModifiedByInterceptors() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .queryLimits(QueryLimits.defaults().withMaxOrderBy(1))
                .parseInterceptor(new ParseInterceptor() {
                    @Override
                    public void afterParse(QuerySpec spec) {
                        spec.orderBy().add(new OrderSpec("age", false));
                    }
                })
                .compileInterceptor(new CompileInterceptor() {
                    @Override
                    public void beforeCompile(QuerySpec spec) {
                        spec.orderBy().add(new OrderSpec("age", false));
                    }
                })
                .build();
        QuerySpec spec = new QuerySpec();
        spec.setTable("customer");
        spec.orderBy().add(new OrderSpec("id", false));

        IllegalArgumentException parseError = assertThrows(IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"customer\",\"orderBy\":[\"id\"]}"));
        IllegalArgumentException compileError = assertThrows(IllegalArgumentException.class,
                () -> engine.compile(spec));
        assertTrue(parseError.getMessage().contains("query.orderBy"));
        assertEquals(parseError.getMessage(), compileError.getMessage());
    }

    @Test
    @DisplayName("Passes the query specification and SQL plan to the compile interceptor")
    void query_compileInterceptor_invokesBeforeAndAfterCompile() {
        AtomicReference<String> seenTable = new AtomicReference<>();
        AtomicReference<String> seenSql = new AtomicReference<>();
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .compileInterceptor(new CompileInterceptor() {
                    @Override
                    public void beforeCompile(QuerySpec spec) {
                        seenTable.set(spec.table());
                    }

                    @Override
                    public void afterCompile(SqlPlan plan) {
                        seenSql.set(plan.sql());
                    }
                })
                .build();

        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"age\"]}");
        assertEquals("customer", seenTable.get());
        assertEquals(plan.sql(), seenSql.get());
    }

    @Test
    @DisplayName("Ignores unknown keys when a lenient handler is configured")
    void parse_lenientUnknownKeyHandler_ignoresUnknownKeys() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .unknownKeyHandler((path, key, allowed) -> {
                })
                .build();

        QuerySpec spec = engine.parse("{\"table\":\"customer\",\"foo\":\"bar\"}");
        assertEquals("customer", spec.table());
    }

    @Test
    @DisplayName("Renders a comparison using the registered custom operator")
    void query_customOperatorAndRenderer_rendersRegisteredOperator() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .operator(new FilterOperator("not_like", OperatorArity.SCALAR))
                .operatorRenderer(new OperatorRenderer() {
                    @Override
                    public boolean supports(FilterOperator op) {
                        return "not_like".equalsIgnoreCase(op.symbol());
                    }

                    @Override
                    public String render(String columnRef, FilterNode node, CompileContext ctx) {
                        return columnRef + " NOT LIKE " + ctx.bind(node.value());
                    }
                })
                .build();

        SqlPlan plan = engine.query(
                "{\"table\":\"customer\",\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"not_like\",\"value\":\"%京%\"}}"
        );
        assertEquals(
                CUSTOMER_DEFAULT_SELECT + " WHERE (t.city NOT LIKE ?) LIMIT ? OFFSET ?",
                plan.sql()
        );
        assertEquals(Arrays.asList("%京%", 20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Keeps operator registrations local to each built engine")
    void build_operatorRegisteredLater_keepsRegistrySnapshot() {
        DslEngineBuilder builder = DslEngine.builder().schema(QuerySchemaFixture.build());
        DslEngine existing = builder.build();

        builder.operator(new FilterOperator("late_eq", OperatorArity.SCALAR));
        DslEngine updated = builder.build();

        String dsl = "{\"table\":\"customer\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"age\",\"op\":\"late_eq\",\"value\":18}}";
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> existing.parse(dsl));
        assertEquals("Unsupported operator \"late_eq\".", error.getMessage());
        assertEquals("late_eq", updated.parse(dsl).where().operator().symbol());
        IllegalArgumentException compileError = assertThrows(IllegalArgumentException.class, () -> updated.query(dsl));
        assertEquals("Unsupported operator \"late_eq\".", compileError.getMessage());
    }

    @Test
    @DisplayName("Requires a query schema to build the engine")
    void build_missingSchema_throwsIllegalStateException() {
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> DslEngine.builder().build()
        );
        assertEquals("A QuerySchema is required to build the DSL engine.", ex.getMessage());
    }
}
