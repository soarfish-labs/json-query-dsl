package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.compile.SqlPlan;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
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
class AggregateMetricJdbcIntegrationTest {

    @Test
    void filtersAndPagesGroupsUsingAMetricOnAJoinedColumn() throws SQLException {
        DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();
        SqlPlan plan = engine.query("{\"table\":\"customer\","
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\"}],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"groupBy\":[\"city\"],\"metrics\":[\"sum:p.amount\",\"avg:age\",\"min:customerName\",\"max:age\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"sum:p.amount\",\"op\":\"gt\",\"value\":15},"
                + "\"orderBy\":[\"sum:p.amount DESC\"],\"pageNum\":2,\"pageSize\":1}");

        assertEquals(Arrays.asList(18, 15, 1, 1L), plan.parameters());
        assertEquals(Arrays.asList(18, 15), plan.countParameters());
        assertEquals(FieldType.DECIMAL, plan.columns().get(1).type());
        assertEquals(FieldType.STRING, plan.columns().get(3).type());
        assertEquals(FieldType.INTEGER, plan.columns().get(4).type());

        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:")) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE customer (id INT, city VARCHAR(20), customer_name VARCHAR(20), age INT)");
                statement.execute("CREATE TABLE purchase (customer_id INT, amount DECIMAL(10, 2))");
                statement.execute("INSERT INTO customer VALUES (1,'Paris','Alice',20), (2,'Paris','Bo',21),"
                        + " (3,'Rome','Carla',30), (4,'Milan','Dino',17), (5,'Berlin','Eva',19)");
                statement.execute("INSERT INTO purchase VALUES (1,12.25), (2,9.50), (3,99), (4,80), (5,10)");
            }

            try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
                bind(statement, plan.parameters());
                try (ResultSet rows = statement.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals("Paris", rows.getString("city"));
                    assertEquals(0, new BigDecimal("21.75").compareTo(rows.getBigDecimal("sum:p.amount")));
                    assertEquals(0, new BigDecimal("20.5").compareTo(rows.getBigDecimal("avg:age")));
                    assertEquals("Alice", rows.getString("min:customerName"));
                    assertEquals(21, rows.getInt("max:age"));
                    assertFalse(rows.next());
                }
            }

            try (PreparedStatement statement = connection.prepareStatement(plan.countSql())) {
                bind(statement, plan.countParameters());
                try (ResultSet rows = statement.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(2, rows.getInt(1));
                    assertFalse(rows.next());
                }
            }
        }
    }

    private static void bind(PreparedStatement statement, List<Object> parameters) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            statement.setObject(i + 1, parameters.get(i));
        }
    }
}
