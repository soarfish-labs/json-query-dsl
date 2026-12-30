package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.OracleDialect;
import org.jsonquerydsl.compile.PostgreSqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.SqlServerDialect;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryRelationSchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 在 H2 兼容模式及指定数据库上执行相同的分页和聚合查询，各次执行使用独立的测试表。
 */
@Tag("integration")
class DatabaseDialectJdbcIntegrationTest {

    private static final List<Object> LIMIT_FIRST = Arrays.asList(18, 10, 1, 2L);
    private static final List<Object> OFFSET_FIRST = Arrays.asList(18, 10, 2L, 1);

    static Stream<Arguments> compatibilityModes() {
        return Stream.of(
                Arguments.of("PostgreSQL", new PostgreSqlDialect(), LIMIT_FIRST),
                Arguments.of("Oracle", new OracleDialect(), OFFSET_FIRST),
                Arguments.of("MSSQLServer", new SqlServerDialect(), OFFSET_FIRST)
        );
    }

    @ParameterizedTest
    @MethodSource("compatibilityModes")
    void h2CompatibilityMode(String mode, SqlDialect dialect, List<Object> parameters) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:;MODE=" + mode)) {
            // H2 不支持 FULL JOIN，完整连接由对应的真实数据库验证。
            verifyQueries(connection, dialect, parameters, JoinType.LEFT);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "jsonquerydsl.postgresql.integration.enabled", matches = "true")
    void postgresql() throws SQLException {
        try (Connection connection = connect("postgresql")) {
            verifyQueries(connection, new PostgreSqlDialect(), LIMIT_FIRST, JoinType.FULL);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "jsonquerydsl.oracle.integration.enabled", matches = "true")
    void oracle() throws SQLException {
        try (Connection connection = connect("oracle")) {
            verifyQueries(connection, new OracleDialect(), OFFSET_FIRST, JoinType.FULL);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "jsonquerydsl.sqlserver.integration.enabled", matches = "true")
    void sqlServer() throws SQLException {
        try (Connection connection = connect("sqlserver")) {
            verifyQueries(connection, new SqlServerDialect(), OFFSET_FIRST, JoinType.FULL);
        }
    }

    private static void verifyQueries(Connection connection, SqlDialect dialect, List<Object> groupedParameters,
                                      JoinType joinType) throws SQLException {
        String table = "JQD_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
        String name = dialect.quoteTableName(table);
        DslEngine engine = engine(table, dialect);
        String query = "{\"table\":\"" + table + "\",";

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE " + name + " (" + dialect.quote("CITY") + " VARCHAR(30), "
                    + dialect.quote("AGE") + " INT PRIMARY KEY, " + dialect.quote("AMOUNT") + " DECIMAL(10,2), "
                    + dialect.quote("JOINED") + " DATE)");
            try {
                try (PreparedStatement insert = connection.prepareStatement("INSERT INTO " + name
                        + " VALUES (?, ?, ?, ?)")) {
                    insertRow(insert, "Paris", 20, "10.50", Date.valueOf("2024-03-15"));
                    insertRow(insert, "Paris", 21, "12.75", Date.valueOf("2023-09-01"));
                    insertRow(insert, "Tokyo", 28, "40.00", null);
                    insertRow(insert, "Milan", 29, "35.00", null);
                    insertRow(insert, "Oslo", 30, "7.00", null);
                    insertRow(insert, "Oslo", 17, "100.00", null);
                }

                verifyGroupedPage(connection, engine, query, groupedParameters);
                verifyJoin(connection, engine, query, joinType);
                verifyUnorderedAggregate(connection, engine, query);
                verifyEmptyAggregate(connection, engine, query);
            } finally {
                statement.executeUpdate("DROP TABLE " + name);
            }
        }
    }

    private static void insertRow(PreparedStatement insert, String city, int age, String amount, Date joined)
            throws SQLException {
        insert.setString(1, city);
        insert.setInt(2, age);
        insert.setBigDecimal(3, new BigDecimal(amount));
        insert.setDate(4, joined);
        insert.executeUpdate();
    }

    private static void verifyGroupedPage(Connection connection, DslEngine engine, String query,
                                          List<Object> expectedParameters) throws SQLException {
        SqlPlan plan = engine.query(query + "\"groupBy\":[\"city\"],"
                + "\"metrics\":[\"sum:amount\",\"avg:age\",\"min:age\",\"max:age\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"sum:amount\",\"op\":\"gt\",\"value\":10},"
                + "\"orderBy\":[\"sum:amount DESC\",\"city\"],\"pageNum\":3,\"pageSize\":1}");
        assertEquals(expectedParameters, plan.parameters());
        assertEquals(Arrays.asList(18, 10), plan.countParameters());

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("Paris", rows.getString("city"));
                assertEquals(0, new BigDecimal("23.25").compareTo(rows.getBigDecimal("sum:amount")));
                assertEquals(0, new BigDecimal("20.5").compareTo(rows.getBigDecimal("avg:age")));
                assertEquals(20, rows.getInt("min:age"));
                assertEquals(21, rows.getInt("max:age"));
                assertFalse(rows.next());
            }
        }
        assertEquals(3L, singleLong(connection, plan.countSql(), plan.countParameters()));
    }

    private static void verifyJoin(Connection connection, DslEngine engine, String query, JoinType type)
            throws SQLException {
        SqlPlan plan = engine.query(query + "\"joins\":[{\"relation\":\"peer\",\"type\":\"" + type + "\"}],"
                + "\"select\":[\"age\",\"peer.city\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"between\",\"values\":[20,21]},"
                + "\"orderBy\":[\"age\"],\"pageSize\":1}");
        assertEquals(Arrays.asList("Paris", 20, 21), plan.countParameters());
        assertEquals(plan.countParameters(), plan.parameters().subList(0, 3));

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(20, rows.getInt("age"));
                assertEquals("Paris", rows.getString("peer.city"));
                assertFalse(rows.next());
            }
        }
        assertEquals(2L, singleLong(connection, plan.countSql(), plan.countParameters()));
    }

    private static void verifyUnorderedAggregate(Connection connection, DslEngine engine, String query)
            throws SQLException {
        QuerySpec spec = engine.parse(query + "\"metrics\":[\"record_count\",\"min:joined\",\"max:joined\"]}");
        spec.setHaving(FilterNode.compare("min:joined", new FilterOperator("gt", OperatorArity.SCALAR),
                Date.valueOf("2023-01-01")));
        SqlPlan plan = engine.compile(spec);

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(6L, rows.getLong("record_count"));
                assertEquals(Date.valueOf("2023-09-01"), rows.getDate("min:joined"));
                assertEquals(Date.valueOf("2024-03-15"), rows.getDate("max:joined"));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(connection, plan.countSql(), plan.countParameters()));
    }

    private static void verifyEmptyAggregate(Connection connection, DslEngine engine, String query)
            throws SQLException {
        SqlPlan plan = engine.query(query + "\"metrics\":[\"sum:age\",\"avg:amount\",\"min:city\",\"max:joined\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gt\",\"value\":100}}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertNull(rows.getObject("sum:age"));
                assertNull(rows.getObject("avg:amount"));
                assertNull(rows.getObject("min:city"));
                assertNull(rows.getObject("max:joined"));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, singleLong(connection, plan.countSql(), plan.countParameters()));
    }

    private static long singleLong(Connection connection, String sql, List<Object> parameters) throws SQLException {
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

    private static DslEngine engine(String table, SqlDialect dialect) {
        TableSchema source = new InMemoryTableSchema(table, "c", Arrays.asList(
                new InMemoryFieldSchema("city", "CITY", FieldType.STRING, true, true),
                new InMemoryFieldSchema("age", "AGE", FieldType.INTEGER, true, true),
                new InMemoryFieldSchema("amount", "AMOUNT", FieldType.DECIMAL, true, true),
                new InMemoryFieldSchema("joined", "JOINED", FieldType.DATE, true, true)
        ));
        RelationSchema peer = new InMemoryRelationSchema("peer", table, table, Arrays.asList(
                RelationCondition.columns("CITY", "CITY"),
                RelationCondition.columns("AGE", "AGE"),
                RelationCondition.fixed("CITY", "Paris")
        ), Cardinality.ONE_TO_ONE, JoinType.FULL);
        return DslEngine.builder()
                .schema(new InMemoryQuerySchema(Collections.singletonList(source), Collections.singletonList(peer)))
                .dialect(dialect)
                .build();
    }

    private static Connection connect(String database) throws SQLException {
        String prefix = "JSON_QUERY_DSL_" + database.toUpperCase(Locale.ROOT);
        String url = required(prefix + "_URL");
        assertTrue(url.startsWith("jdbc:" + database + ":"), "Expected a " + database + " JDBC URL.");
        return DriverManager.getConnection(url, required(prefix + "_USER"), required(prefix + "_PASSWORD"));
    }

    private static String required(String variable) {
        String value = System.getenv(variable);
        assertTrue(value != null && !value.trim().isEmpty(), "Set " + variable + " to run this integration test.");
        return value;
    }
}
