package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class CompositeRelationJdbcIntegrationTest {

    private static final String SCHEMA = "tables:\n"
            + "  - name: customer\n"
            + "    fields:\n"
            + "      - {id: id, column: id, type: INTEGER}\n"
            + "      - {id: tenant, column: tenant_id, type: INTEGER}\n"
            + "  - name: purchase\n"
            + "    fields:\n"
            + "      - {id: amount, column: amount, type: INTEGER}\n"
            + "relations:\n"
            + "  - id: purchases\n"
            + "    fromTable: customer\n"
            + "    toTable: purchase\n"
            + "    on:\n"
            + "      - {fromColumn: id, toColumn: customer_id}\n"
            + "      - {fromColumn: tenant_id, toColumn: tenant_id}\n"
            + "      - {toColumn: deleted, op: eq, value: 0}\n";
    private static final String LEFT_JOIN = "{\"table\":\"customer\","
            + "\"joins\":[{\"relation\":\"purchases\",\"type\":\"LEFT\",\"alias\":\"p\"}],";

    private final DslEngine engine = DslEngine.builder().schema(YamlQuerySchema.fromYaml(SCHEMA)).build();

    @Test
    void leftJoinKeepsCustomersWithOnlyDeletedOrMissingPurchases() throws SQLException {
        SqlPlan plan = engine.query(LEFT_JOIN + "\"select\":[\"tenant\",\"p.amount\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"eq\",\"value\":7},"
                + "\"orderBy\":[\"tenant\"]}");

        assertEquals(Arrays.asList(0, 7), plan.countParameters());
        assertResults(plan, new Integer[][]{{1, 10}, {2, 90}, {3, null}, {4, null}}, 4);
    }

    @Test
    void existsAppliesAllRelationConditionsAndTheInnerFilter() throws SQLException {
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"id\",\"tenant\"],"
                + "\"where\":{\"type\":\"exists\",\"relation\":\"purchases\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"amount\",\"op\":\"gt\",\"value\":20}}}");

        assertEquals(Arrays.asList(0, 20), plan.countParameters());
        assertResults(plan, new Integer[][]{{7, 2}}, 1);
    }

    @Test
    void bindsJoinValuesBeforeWhereHavingAndPagination() throws SQLException {
        SqlPlan plan = engine.query(LEFT_JOIN + "\"groupBy\":[\"tenant\"],\"metrics\":[\"sum:p.amount\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"gte\",\"value\":7},"
                + "\"having\":{\"type\":\"compare\",\"field\":\"sum:p.amount\",\"op\":\"gt\",\"value\":25},"
                + "\"orderBy\":[\"tenant\"],\"pageNum\":2,\"pageSize\":1}");

        assertEquals(Arrays.asList(0, 7, 25, 1, 1L), plan.parameters());
        assertEquals(Arrays.asList(0, 7, 25), plan.countParameters());
        assertResults(plan, new Integer[][]{{2, 90}}, 2);
    }

    private static void assertResults(SqlPlan plan, Integer[][] expected, int total) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE customer (id INT, tenant_id INT, PRIMARY KEY (id, tenant_id))");
                statement.execute("CREATE TABLE purchase (customer_id INT, tenant_id INT, amount INT, deleted INT)");
                statement.execute("INSERT INTO customer VALUES (7,1), (7,2), (7,3), (7,4), (8,1)");
                statement.execute("INSERT INTO purchase VALUES "
                        + "(7,1,10,0), (7,1,75,1), (7,2,90,0), (7,3,80,1), (8,1,20,0)");
            }

            assertRows(connection, plan.sql(), plan.parameters(), expected);
            assertRows(connection, plan.countSql(), plan.countParameters(), new Integer[][]{{total}});
        }
    }

    private static void assertRows(Connection connection, String sql, List<Object> params, Integer[][] expected)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                statement.setObject(i + 1, params.get(i));
            }
            try (ResultSet rows = statement.executeQuery()) {
                for (Integer[] row : expected) {
                    assertTrue(rows.next());
                    for (int i = 0; i < row.length; i++) {
                        assertEquals(row[i], rows.getObject(i + 1, Integer.class));
                    }
                }
                assertFalse(rows.next());
            }
        }
    }
}
