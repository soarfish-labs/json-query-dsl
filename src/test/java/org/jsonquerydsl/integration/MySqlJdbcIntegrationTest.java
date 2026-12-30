package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.MySqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.SqlTableNaming;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryRelationSchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
@EnabledIfSystemProperty(named = "jsonquerydsl.mysql.integration.enabled", matches = "true")
class MySqlJdbcIntegrationTest {

    private static final String CUSTOMER = "json_query_dsl_mysql_test_customer";
    private static final String PURCHASE = "json_query_dsl_mysql_test_purchase";
    private static final String CUSTOMER_QUERY = "{\"table\":\"" + CUSTOMER + "\",";
    private static final String RELATION = "customer_purchases";

    private final DslEngine engine = engine(CUSTOMER, PURCHASE, SqlTableNaming.GENERATED);
    private Connection connection;
    private String catalog;

    @BeforeEach
    void openDatabase() {
        String url = System.getenv("JSON_QUERY_DSL_MYSQL_URL");
        assertTrue(url != null && url.startsWith("jdbc:mysql:"), "Set JSON_QUERY_DSL_MYSQL_URL to a MySQL JDBC URL.");
        Properties credentials = new Properties();
        addCredential(credentials, "user", "JSON_QUERY_DSL_MYSQL_USER");
        addCredential(credentials, "password", "JSON_QUERY_DSL_MYSQL_PASSWORD");

        try {
            connection = DriverManager.getConnection(url, credentials);
            catalog = connection.getCatalog();
            assertTrue(catalog != null && !catalog.isEmpty(), "The MySQL JDBC URL must select a database.");

            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TEMPORARY TABLE " + CUSTOMER
                        + " (id INT PRIMARY KEY, city VARCHAR(30), age INT, record_count INT)");
                statement.executeUpdate("INSERT INTO " + CUSTOMER + " VALUES "
                        + "(1, 'Paris', 30, 0), (2, 'Paris', 30, 0), (3, 'Paris', 40, 7), "
                        + "(4, 'Berlin', 20, 9), (5, 'Berlin', 25, 10), (6, 'Rome', 35, 11), (7, 'Rome', 10, 12)");
                statement.execute("CREATE TEMPORARY TABLE " + PURCHASE
                        + " (customer_id INT, city VARCHAR(30), amount DECIMAL(10, 2), deleted INT)");
                statement.executeUpdate("INSERT INTO " + PURCHASE + " VALUES "
                        + "(1, 'Paris', 12.50, 0), (1, 'Paris', 18.75, 0), (2, 'Paris', 21.00, 0), "
                        + "(1, 'Rome', 90.00, 0), (1, 'Paris', 95.00, 1)");
            }
        } catch (SQLException ex) {
            throw jdbcFailure("open connection or create temporary tables", ex);
        }
    }

    @AfterEach
    void closeDatabase() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ex) {
                throw jdbcFailure("close connection", ex);
            }
        }
    }

    @Test
    void computesNewMetricsWithMysqlAliases() throws SQLException {
        SqlPlan plan = engine.query(CUSTOMER_QUERY + "\"metrics\":[\"sum:age\",\"avg:age\",\"min:city\",\"max:age\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Berlin\"}}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(45L, rows.getLong("sum:age"));
                assertEquals(0, new BigDecimal("22.5").compareTo(rows.getBigDecimal("avg:age")));
                assertEquals("Berlin", rows.getString("min:city"));
                assertEquals(25, rows.getInt("max:age"));
                assertFalse(rows.next());
            }
        }
        assertEquals(1L, count(plan));
    }

    @Test
    void countsGroupsAfterHavingUsesMetricExpression() {
        SqlPlan plan = engine.query(CUSTOMER_QUERY + "\"groupBy\":[\"city\"],"
                + "\"metrics\":[\"record_count\",\"count_distinct:age\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"count_distinct:age\",\"op\":\"gt\",\"value\":1},"
                + "\"orderBy\":[\"record_count DESC\",\"city\"],\"pageNum\":2,\"pageSize\":1}");

        assertTrue(plan.sql().contains("COUNT(DISTINCT `c`.`age`) > ?"));
        assertTrue(plan.countSql().contains("COUNT(DISTINCT `c`.`age`) > ?"));
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals("Berlin", rows.getString("city"));
                assertEquals(2L, rows.getLong("record_count"));
                assertEquals(2L, rows.getLong("count_distinct:age"));
                assertFalse(rows.next());
            }
        } catch (SQLException ex) {
            throw jdbcFailure("execute grouped query", ex);
        }
        assertEquals(2L, count(plan));
    }

    @Test
    void havingUsesMetricWhenAGroupedColumnHasTheSameName() {
        SqlPlan plan = engine.query(CUSTOMER_QUERY + "\"groupBy\":[\"bucket\"],\"metrics\":[\"record_count\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"lte\",\"value\":4},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"record_count\",\"op\":\"gt\",\"value\":1},"
                + "\"orderBy\":[\"bucket\"]}");

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt("bucket"));
                assertEquals(2L, rows.getLong("record_count"));
                assertFalse(rows.next());
            }
        } catch (SQLException ex) {
            throw jdbcFailure("execute metric filter with a same-named source column", ex);
        }
        assertEquals(1L, count(plan));
    }

    @Test
    void sortsByReservedOutputAlias() {
        SqlPlan plan = engine.query(CUSTOMER_QUERY + "\"select\":[\"id\",\"select\"],"
                + "\"orderBy\":[\"select DESC\",\"id\"],\"pageSize\":2}");

        assertTrue(plan.sql().contains("ORDER BY `select` DESC"));
        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertEquals("select", rows.getMetaData().getColumnLabel(2));
                assertTrue(rows.next());
                assertEquals(3, rows.getInt("id"));
                assertEquals(40, rows.getInt("select"));
                assertTrue(rows.next());
                assertEquals(6, rows.getInt("id"));
                assertEquals(35, rows.getInt("select"));
                assertFalse(rows.next());
            }
        } catch (SQLException ex) {
            throw jdbcFailure("execute query sorted by a reserved output alias", ex);
        }
        assertEquals(7L, count(plan));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void joinsQualifiedTablesWithConfiguredNaming(boolean businessAliases) {
        String customer = catalog + "." + CUSTOMER;
        String purchase = catalog + "." + PURCHASE;
        SqlTableNaming naming = businessAliases
                ? SqlTableNaming.provided((table, relation, suggested) -> relation == null ? "select" : suggested)
                : SqlTableNaming.GENERATED;
        DslEngine qualifiedEngine = engine(customer, purchase, naming);
        QuerySpec spec = qualifiedEngine.parse(CUSTOMER_QUERY + "\"select\":[\"id\",\"p.amount\"],"
                + "\"joins\":[{\"relation\":\"" + RELATION + "\",\"alias\":\"p\",\"type\":\"LEFT\"}],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"lte\",\"value\":3},"
                + "\"orderBy\":[\"id\",\"p.amount DESC\"],\"pageSize\":1}");
        spec.setTable(customer);
        SqlPlan plan = qualifiedEngine.compile(spec);
        assertEquals(Arrays.asList(0, 3, 1, 0L), plan.parameters());
        assertEquals(Arrays.asList(0, 3), plan.countParameters());

        try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
            bind(statement, plan.parameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt("id"));
                assertEquals(new BigDecimal("18.75"), rows.getBigDecimal("p.amount"));
                assertFalse(rows.next());
            }
        } catch (SQLException ex) {
            throw jdbcFailure("execute query joining qualified tables", ex);
        }
        assertEquals(4L, count(plan));
    }

    private static DslEngine engine(String customer, String purchase, SqlTableNaming naming) {
        TableSchema customerSchema = new InMemoryTableSchema(customer, "c", Arrays.asList(
                new InMemoryFieldSchema("id", "id", FieldType.INTEGER, true, true),
                new InMemoryFieldSchema("city", "city", FieldType.STRING, true, true),
                new InMemoryFieldSchema("age", "age", FieldType.INTEGER, true, true),
                new InMemoryFieldSchema("bucket", "record_count", FieldType.INTEGER, true, true),
                new InMemoryFieldSchema("select", "age", FieldType.INTEGER, true, true)
        ));
        TableSchema purchaseSchema = new InMemoryTableSchema(purchase, "p",
                Collections.singletonList(new InMemoryFieldSchema("amount", "amount", FieldType.DECIMAL, true, true)));
        RelationSchema relation = new InMemoryRelationSchema(RELATION, customer, purchase, Arrays.asList(
                RelationCondition.columns("id", "customer_id"),
                RelationCondition.columns("city", "city"),
                RelationCondition.fixed("deleted", 0)
        ), Cardinality.ONE_TO_MANY, JoinType.LEFT);
        return DslEngine.builder()
                .schema(new InMemoryQuerySchema(Arrays.asList(customerSchema, purchaseSchema),
                        Collections.singletonList(relation)))
                .dialect(new MySqlDialect())
                .tableNaming(naming)
                .build();
    }

    private long count(SqlPlan plan) {
        try (PreparedStatement statement = connection.prepareStatement(plan.countSql())) {
            bind(statement, plan.countParameters());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                long value = rows.getLong(1);
                assertFalse(rows.next());
                return value;
            }
        } catch (SQLException ex) {
            throw jdbcFailure("execute count query", ex);
        }
    }

    private static void bind(PreparedStatement statement, List<Object> parameters) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            statement.setObject(i + 1, parameters.get(i));
        }
    }

    private static void addCredential(Properties credentials, String key, String variable) {
        String value = System.getenv(variable);
        if (value != null) {
            credentials.setProperty(key, value);
        }
    }

    private static AssertionError jdbcFailure(String operation, SQLException exception) {
        return new AssertionError("MySQL JDBC could not " + operation + " (SQLState " + exception.getSQLState()
                + ", error code " + exception.getErrorCode() + ").");
    }
}
