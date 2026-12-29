package org.jsonquerydsl.examples.mybatis;

import org.apache.ibatis.session.SqlSession;
import org.jsonquerydsl.examples.mybatis.MyBatisProviderDemo.CustomerMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 MyBatis 实际执行结果、参数顺序和示例的查询限制。
 */
class QueryPlanProviderTest {

    @Test
    void returnsSecondPageAndCountsGroupsBeforePagination() throws IOException, SQLException {
        String query = MyBatisProviderDemo.readQuery();
        try (SqlSession session = MyBatisProviderDemo.createSessionFactory().openSession()) {
            MyBatisProviderDemo.seedDatabase(session.getConnection());
            CustomerMapper mapper = session.getMapper(CustomerMapper.class);
            List<Map<String, Object>> rows = mapper.selectRows(query);

            assertEquals(1, rows.size());
            assertEquals("Shanghai", rows.get(0).get("CITY"));
            assertEquals(3L, rows.get(0).get("RECORD_COUNT"));
            assertEquals(2L, mapper.selectCount(query));
        }
    }

    @Test
    void bindsFilterAndHavingForBothStatementsAndPaginatesOnlyRows() throws IOException {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("dsl", MyBatisProviderDemo.readQuery());

        String rows = QueryPlanProvider.selectRows(arguments);
        assertTrue(rows.contains("= #{params[0]}"));
        assertTrue(rows.contains(">= #{params[1]}"));
        assertTrue(rows.endsWith("LIMIT #{params[2]} OFFSET #{params[3]}"));
        assertEquals(Arrays.asList("ACTIVE", 2, 1, 1L), arguments.get("params"));

        String count = QueryPlanProvider.selectCount(arguments);
        assertTrue(count.contains("= #{params[0]}"));
        assertTrue(count.contains(">= #{params[1]}"));
        assertFalse(count.contains("LIMIT"));
        assertEquals(Arrays.asList("ACTIVE", 2), arguments.get("params"));
    }

    @Test
    void treatsQuotesAndQuestionMarksInValuesAsData() throws SQLException {
        String query = "{\"table\":\"customer\",\"select\":[\"city\"],\"countMode\":\"NONE\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"O'Hara?\"}}";
        try (SqlSession session = MyBatisProviderDemo.createSessionFactory().openSession()) {
            MyBatisProviderDemo.seedDatabase(session.getConnection());
            try (PreparedStatement insert = session.getConnection().prepareStatement(
                    "INSERT INTO customer VALUES (?, 'ACTIVE')")) {
                insert.setString(1, "O'Hara?");
                insert.executeUpdate();
            }

            List<Map<String, Object>> rows = session.getMapper(CustomerMapper.class).selectRows(query);
            assertEquals(1, rows.size());
            assertEquals("O'Hara?", rows.get(0).get("CITY"));
        }
    }

    @Test
    void rejectsCountWhenDisabled() {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("dsl", "{\"table\":\"customer\",\"select\":[\"city\"],\"countMode\":\"NONE\"}");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> QueryPlanProvider.selectCount(arguments));
        assertTrue(error.getMessage().contains("no count statement"));
        assertFalse(arguments.containsKey("params"));
    }

    @Test
    void rejectsOperatorsWithoutMyBatisBindings() {
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("dsl", "{\"table\":\"customer\",\"select\":[\"city\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"like\",\"value\":\"S%\"}}");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> QueryPlanProvider.selectRows(arguments));
        assertTrue(error.getMessage().contains("Unsupported demo operator: like"));
    }
}
