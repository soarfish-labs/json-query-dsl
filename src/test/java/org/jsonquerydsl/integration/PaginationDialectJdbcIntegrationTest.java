package org.jsonquerydsl.integration;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.compile.AnsiSqlDialect;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class PaginationDialectJdbcIntegrationTest {

    @Test
    void executesPaginationWithOffsetBeforePageSize() throws SQLException {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .dialect(new OffsetFirstDialect())
                .build();
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"id\",\"op\":\"gt\",\"value\":1},"
                + "\"orderBy\":[\"id\"],\"pageNum\":3,\"pageSize\":2}");

        assertTrue(plan.sql().endsWith(" OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"));
        assertEquals(Arrays.asList(1, 4L, 2), plan.parameters());
        assertEquals(Collections.singletonList(1), plan.countParameters());

        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:")) {
            try (Statement setup = connection.createStatement()) {
                setup.execute("CREATE TABLE customer (id INT PRIMARY KEY)");
                setup.execute("INSERT INTO customer VALUES (1), (2), (3), (4), (5), (6), (7), (8)");
            }

            try (PreparedStatement statement = connection.prepareStatement(plan.sql())) {
                bind(statement, plan.parameters());
                try (ResultSet rows = statement.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(6, rows.getInt(1));
                    assertTrue(rows.next());
                    assertEquals(7, rows.getInt(1));
                    assertFalse(rows.next());
                }
            }

            try (PreparedStatement statement = connection.prepareStatement(plan.countSql())) {
                bind(statement, plan.countParameters());
                try (ResultSet rows = statement.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(7L, rows.getLong(1));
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

    private static final class OffsetFirstDialect implements SqlDialect {
        private final SqlDialect standard = new AnsiSqlDialect();

        @Override
        public String quote(String identifier) {
            return standard.quote(identifier);
        }

        @Override
        public String paginationClause() {
            return standard.paginationClause();
        }

        @Override
        public String renderPagination(PageWindow window, CompileContext ctx) {
            return " OFFSET " + ctx.bind(window.offset()) + " ROWS FETCH NEXT "
                    + ctx.bind(window.pageSize()) + " ROWS ONLY";
        }

        @Override
        public String countExpression() {
            return standard.countExpression();
        }
    }
}
