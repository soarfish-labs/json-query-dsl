package org.jsonquerydsl.examples;

import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.yaml.YamlQuerySchema;

import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;
import java.util.StringJoiner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 加载示例资源，通过 JDBC 执行数据查询与计数查询。
 */
final class Examples {

    private static final String URL = "jdbc:h2:mem:;INIT=RUNSCRIPT FROM 'classpath:dsl/data.sql'";

    private Examples() {
    }

    static QuerySchema schema() {
        return YamlQuerySchema.fromClasspath("/dsl/schema.yml");
    }

    static String dsl(String name) {
        InputStream input = Examples.class.getResourceAsStream("/dsl/" + name + ".json");
        if (input == null) {
            throw new IllegalArgumentException("找不到示例 " + name);
        }
        try (Scanner scanner = new Scanner(input, "UTF-8")) {
            return scanner.useDelimiter("\\A").next();
        }
    }

    static void assertResult(SqlPlan plan, String expectedRows, Integer total) throws SQLException {
        try (Connection connection = DriverManager.getConnection(URL)) {
            assertEquals(expectedRows, query(connection, plan.sql(), plan.parameters()));
            if (total == null) {
                assertNull(plan.countSql());
                assertTrue(plan.countParameters().isEmpty());
            } else {
                assertEquals(total.toString(), query(connection, plan.countSql(), plan.countParameters()));
            }
        }
    }

    private static String query(Connection connection, String sql, List<Object> parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.size(); i++) {
                statement.setObject(i + 1, parameters.get(i));
            }
            try (ResultSet rows = statement.executeQuery()) {
                String result = format(rows);
                System.out.println(sql + "  " + parameters + "  ->  " + result);
                return result;
            }
        }
    }

    private static String format(ResultSet rows) throws SQLException {
        StringJoiner result = new StringJoiner(" / ");
        int columns = rows.getMetaData().getColumnCount();
        while (rows.next()) {
            StringJoiner values = new StringJoiner(",");
            for (int i = 1; i <= columns; i++) {
                Object value = rows.getObject(i);
                values.add(value instanceof BigDecimal
                        ? ((BigDecimal) value).stripTrailingZeros().toPlainString() : String.valueOf(value));
            }
            result.add(values.toString());
        }
        return result.toString();
    }
}
