package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.SqlTableNaming;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class H2JdbcIntegrationTest {

    private static final String QUALIFIED_SCHEMA = "tables:\n"
            + "  - name: PUBLIC.customer\n"
            + "    alias: t\n"
            + "    fields:\n"
            + "      - {id: id, column: id, type: INTEGER}\n"
            + "  - name: PUBLIC.purchase\n"
            + "    fields:\n"
            + "      - {id: amount, column: amount, type: DECIMAL}\n"
            + "relations:\n"
            + "  - id: customer_purchases\n"
            + "    fromTable: PUBLIC.customer\n"
            + "    toTable: PUBLIC.purchase\n"
            + "    fromColumn: id\n"
            + "    toColumn: customer_id\n";

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();
    private Connection connection;

    @BeforeEach
    void openDatabase() throws SQLException {
        connection = DriverManager.getConnection("jdbc:h2:mem:");
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE customer (id INT PRIMARY KEY, city VARCHAR(30), age INT)");
            statement.execute("INSERT INTO customer VALUES (1, 'Paris', 30), (2, 'Paris', 30), (3, 'Paris', 40), "
                    + "(4, 'Berlin', 20), (5, 'Berlin', 25), (6, 'Rome', 35), (7, 'Rome', 10)");
            statement.execute("CREATE TABLE purchase (customer_id INT, amount DECIMAL(10, 2))");
            statement.execute("INSERT INTO purchase VALUES (1, 12.50), (2, 21.00)");
        }
    }

    @AfterEach
    void closeDatabase() throws SQLException {
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void pagesFilteredRowsAndCountsAllMatches() throws SQLException {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Paris\"},"
                + "\"orderBy\":[\"id\"],\"pageNum\":2,\"pageSize\":1}");

        assertEquals(2L, singleLong(plan.sql(), plan.parameters()));
        assertEquals(3L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void appliesUserFilterToTheWholeContributedDisjunction() throws SQLException {
        DslEngine configuredEngine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor((spec, table, ctx) -> "t.id = " + ctx.bind(1) + " OR t.id = " + ctx.bind(2))
                .build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"eq\",\"value\":2}}");

        assertEquals(2L, singleLong(plan.sql(), plan.parameters()));
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void appliesAndToTheWholeCustomOperatorPredicate() throws SQLException {
        DslEngine configuredEngine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .operator(new FilterOperator("either_id", OperatorArity.SCALAR))
                .operatorRenderer(new OperatorRenderer() {
                    @Override
                    public boolean supports(FilterOperator operator) {
                        return "either_id".equals(operator.symbol());
                    }

                    @Override
                    public String render(String columnRef, FilterNode node, CompileContext ctx) {
                        return columnRef + " = " + ctx.bind(1) + " OR " + columnRef + " = " + ctx.bind(node.value());
                    }
                })
                .build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"and\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"id\",\"op\":\"either_id\",\"value\":2},"
                + "{\"type\":\"compare\",\"field\":\"id\",\"op\":\"gt\",\"value\":1}]}}");

        assertEquals(2L, singleLong(plan.sql(), plan.parameters()));
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " \t")
    void ignoresBindingsFromAnOmittedContribution(String omitted) throws SQLException {
        DslEngine configuredEngine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .clauseContributor((spec, table, ctx) -> "t.age >= " + ctx.bind(18))
                .clauseContributor((spec, table, ctx) -> {
                    ctx.bind(99);
                    return omitted;
                })
                .build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"eq\",\"value\":2}}");

        assertEquals(2L, singleLong(plan.sql(), plan.parameters()));
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void resolvesHavingToTheMetricWhenItsNameMatchesAGroupedPhysicalColumn() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE scores (record_count INT)");
            statement.execute("INSERT INTO scores VALUES (0), (0), (7), (9)");
        }
        String yaml = "tables:\n"
                + "  - name: scores\n"
                + "    fields:\n"
                + "      - {id: bucket, column: record_count, type: INTEGER}\n";
        DslEngine configuredEngine = DslEngine.builder().schema(YamlQuerySchema.fromYaml(yaml)).build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"scores\",\"groupBy\":[\"bucket\"],"
                + "\"metrics\":[\"record_count\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":1}}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt("bucket"));
                assertEquals(2L, rows.getLong("record_count"));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void exposesLogicalDefaultProjectionAndDeclaredMetricType() throws SQLException {
        String yaml = "tables:\n"
                + "  - name: customer\n"
                + "    fields:\n"
                + "      - {id: displayName, column: city, type: STRING}\n";
        DslEngine configuredEngine = DslEngine.builder()
                .schema(YamlQuerySchema.fromYaml(yaml))
                .metric(new MetricFunction() {
                    @Override
                    public boolean supports(String metric) {
                        return "first_city".equals(metric);
                    }

                    @Override
                    public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
                        return "MIN(" + columns.columnRef("displayName") + ")";
                    }

                    @Override
                    public FieldType resultType(String metric) {
                        return FieldType.STRING;
                    }
                })
                .build();
        SqlPlan rowsPlan = configuredEngine.query("{\"table\":\"customer\","
                + "\"orderBy\":[\"displayName\"],\"pageSize\":1}");
        SqlPlan metricPlan = configuredEngine.query("{\"table\":\"customer\",\"metrics\":[\"first_city\"]}");

        try (PreparedStatement statement = connection.prepareStatement(rowsPlan.sql())) {
            bind(statement, rowsPlan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("Berlin", rows.getString(rowsPlan.columns().get(0).name()));
            }
        }
        assertEquals(FieldType.STRING, metricPlan.columns().get(0).type());
        try (PreparedStatement statement = connection.prepareStatement(metricPlan.sql())) {
            bind(statement, metricPlan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("Berlin", rows.getObject(metricPlan.columns().get(0).name()));
            }
        }
    }

    @Test
    void queriesQualifiedReservedPhysicalNamesWithoutAnExplicitAlias() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE PUBLIC.\"order\" (\"select\" INT PRIMARY KEY)");
            statement.execute("INSERT INTO PUBLIC.\"order\" VALUES (1), (2)");
        }

        String yaml = "tables:\n"
                + "  - name: PUBLIC.order\n"
                + "    fields:\n"
                + "      - {id: id, column: select, type: INTEGER}\n";
        DslEngine qualifiedEngine = DslEngine.builder().schema(YamlQuerySchema.fromYaml(yaml)).build();
        SqlPlan plan = qualifiedEngine.query("{\"table\":\"PUBLIC.order\",\"select\":[\"id\"],"
                + "\"orderBy\":[\"id\"],\"pageSize\":1}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt("id"));
                assertFalse(rows.next());
            }
        }
        assertEquals(2L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void preservesQuotedPhysicalNamesContainingDotsAndEscapedQuotes() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE PUBLIC.\"order\"\".items\" (\"item\"\"-code\" INT PRIMARY KEY)");
            statement.execute("INSERT INTO PUBLIC.\"order\"\".items\" VALUES (7)");
        }

        String yaml = "tables:\n"
                + "  - name: 'PUBLIC.\"order\"\".items\"'\n"
                + "    alias: t\n"
                + "    fields:\n"
                + "      - {id: id, column: '\"item\"\"-code\"', type: INTEGER}\n";
        DslEngine qualifiedEngine = DslEngine.builder().schema(YamlQuerySchema.fromYaml(yaml)).build();
        QuerySpec spec = new QuerySpec();
        spec.setTable("PUBLIC.\"order\"\".items\"");
        SqlPlan plan = qualifiedEngine.compile(spec);

        assertEquals(7L, singleLong(plan.sql(), plan.parameters()));
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void keepsRegularH2PhysicalNamesUnquotedAndSpecialOutputAliasesQuoted() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE PUBLIC.caf\u00e9$ledger (cost$usd INT)");
            statement.execute("INSERT INTO PUBLIC.caf\u00e9$ledger VALUES (9)");
        }

        String yaml = "tables:\n"
                + "  - name: PUBLIC.caf\u00e9$ledger\n"
                + "    fields:\n"
                + "      - {id: cost$, column: cost$usd, type: INTEGER}\n";
        DslEngine qualifiedEngine = DslEngine.builder().schema(YamlQuerySchema.fromYaml(yaml)).build();
        SqlPlan plan = qualifiedEngine.query("{\"table\":\"PUBLIC.caf\u00e9$ledger\",\"select\":[\"cost$\"]}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("cost$", rows.getMetaData().getColumnLabel(1));
                assertEquals(9, rows.getInt(1));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @Test
    void countsGroupsAfterHavingAndResolvesDistinctAlias() throws SQLException {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"groupBy\":[\"city\"],"
                + "\"metrics\":[\"record_count\",\"count_distinct:age\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"count_distinct:age\",\"op\":\"gt\",\"value\":1},"
                + "\"orderBy\":[\"record_count DESC\",\"count_distinct:age DESC\",\"city\"],"
                + "\"pageNum\":2,\"pageSize\":1}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("Berlin", rows.getString("city"));
                assertEquals(2L, rows.getLong("record_count"));
                assertEquals(2L, rows.getLong("count_distinct:age"));
                assertFalse(rows.next());
            }
        }
        assertEquals(2L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @ParameterizedTest
    @CsvSource({"select, order", "SeLeCt, value"})
    void readsReservedGroupAndMetricAliases(String group, String metric) throws SQLException {
        String yaml = "tables:\n"
                + "  - name: customer\n"
                + "    alias: t\n"
                + "    fields:\n"
                + "      - {id: " + group + ", column: age, type: INTEGER}\n";
        DslEngine configuredEngine = DslEngine.builder()
                .schema(YamlQuerySchema.fromYaml(yaml))
                .metric(new MetricFunction() {
                    @Override
                    public boolean supports(String requestedMetric) {
                        return metric.equals(requestedMetric);
                    }

                    @Override
                    public String render(String requestedMetric, ColumnResolver columns, SqlDialect dialect) {
                        return "COUNT(*)";
                    }
                })
                .build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"customer\",\"groupBy\":[\"" + group + "\"],"
                + "\"metrics\":[\"" + metric + "\"],\"having\":{\"type\":\"and\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"" + group + "\",\"op\":\"gt\",\"value\":20},"
                + "{\"type\":\"compare\",\"field\":\"" + metric + "\",\"op\":\"gt\",\"value\":1}]},"
                + "\"orderBy\":[\"" + group + " DESC\",\"" + metric + "\"]}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(group, rows.getMetaData().getColumnLabel(1));
                assertEquals(metric, rows.getMetaData().getColumnLabel(2));
                assertEquals(30, rows.getInt(group));
                assertEquals(2L, rows.getLong(metric));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @ParameterizedTest
    @CsvSource({"18, 6", "100, 0"})
    void countsUngroupedAggregateAsOneResultRow(int minimumAge, long metricValue) throws SQLException {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"metrics\":[\"record_count\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":" + minimumAge + "}}");

        assertEquals(metricValue, singleLong(plan.sql(), plan.parameters()));
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @ParameterizedTest
    @CsvSource({", customer_purchases", "p, p", "SELECT, SELECT"})
    void projectsAndSortsThroughChainedJoins(String alias, String reference) throws SQLException {
        String amountField = reference + ".amount";
        String cityField = QuerySchemaFixture.PURCHASE_CUSTOMER + ".city";
        String aliasProperty = alias == null ? "" : ",\"alias\":\"" + alias + "\"";
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"" + amountField + "\",\"" + cityField + "\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"type\":\"INNER\"" + aliasProperty + "},"
                + "{\"relation\":\"" + QuerySchemaFixture.PURCHASE_CUSTOMER + "\",\"from\":\"" + reference + "\"}],"
                + "\"orderBy\":[\"" + amountField + " DESC\"],\"pageSize\":1}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(new BigDecimal("21.00"), rows.getBigDecimal(amountField));
                assertEquals("Paris", rows.getString(cityField));
                assertFalse(rows.next());
            }
        }
        assertEquals(2L, singleLong(plan.countSql(), plan.countParameters()));
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("tableNamingCases")
    void executesJoinExistsAndCountWithConfiguredTableNaming(
            SqlTableNaming naming, String expectedJoin, String expectedCorrelation
    ) throws SQLException {
        DslEngine configuredEngine = DslEngine.builder()
                .schema(YamlQuerySchema.fromYaml(QUALIFIED_SCHEMA))
                .tableNaming(naming)
                .build();
        SqlPlan plan = configuredEngine.query("{\"table\":\"PUBLIC.customer\",\"select\":[\"t.id\",\"p.amount\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"type\":\"INNER\"}],"
                + "\"where\":{\"type\":\"exists\",\"relation\":\"customer_purchases\",\"where\":{\"type\":\"compare\","
                + "\"field\":\"customer_purchases.amount\",\"op\":\"gt\",\"value\":20}}}");

        assertTrue(plan.sql().contains(expectedJoin));
        assertTrue(plan.countSql().contains(expectedJoin));
        assertTrue(plan.sql().contains(expectedCorrelation));
        assertTrue(plan.countSql().contains(expectedCorrelation));
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(2, rows.getInt("t.id"));
                assertEquals(new BigDecimal("21.00"), rows.getBigDecimal("p.amount"));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(plan.countSql(), plan.countParameters()));
    }

    private static Stream<Arguments> tableNamingCases() {
        return Stream.of(
                Arguments.of(SqlTableNaming.GENERATED,
                        "FROM PUBLIC.customer t INNER JOIN PUBLIC.purchase t1 ON t.id = t1.customer_id",
                        "FROM PUBLIC.purchase t2 WHERE t2.customer_id = t.id"),
                Arguments.of(SqlTableNaming.provided((table, relation, suggested) ->
                                relation == null ? "select" : "purchase_" + suggested),
                        "FROM PUBLIC.customer \"select\" INNER JOIN PUBLIC.purchase \"purchase_t1\""
                                + " ON \"select\".id = \"purchase_t1\".customer_id",
                        "FROM PUBLIC.purchase \"purchase_t2\" WHERE \"purchase_t2\".customer_id = \"select\".id")
        );
    }

    private long singleLong(String sql, List<Object> parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                long value = rows.getLong(1);
                assertFalse(rows.next());
                return value;
            }
        }
    }

    private static void bind(PreparedStatement statement, List<Object> parameters) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            statement.setObject(i + 1, parameters.get(i));
        }
    }
}
