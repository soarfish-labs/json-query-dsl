package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EngineTest {

    /**
     * 接收 Map，补上稳定排序，再编译。显式选列最多两项，禁止聚合。
     */
    @Test
    void mapToPlan() {
        QueryLimits limits = QueryLimits.defaults()
                .withMaxSelectFields(2)
                .withMaxMetrics(0)
                .withMaxGroupBy(0)
                .withMaxOrderBy(1);
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).queryLimits(limits).build();

        Map<String, Object> input = Collections.singletonMap("table", "customer");
        QuerySpec spec = engine.parse(input);
        spec.setSelect(Arrays.asList("id", "city"));
        spec.setOrderBy(Collections.singletonList(new OrderSpec("id", false)));
        spec.setPageSize(500);

        SqlPlan plan = engine.compile(spec);
        assertEquals(200, plan.pageSize());
        assertNotNull(plan.pageNote());
        assertThrows(IllegalArgumentException.class, () -> engine.query(Examples.dsl("aggregate/summary")));
    }

    /**
     * 用 Java 定义字段。两个布尔参数依次是 queryable 和 returnable。
     */
    @Test
    void fieldPermissions() throws SQLException {
        TableSchema customer = new InMemoryTableSchema("customer", "c", Arrays.asList(
                new InMemoryFieldSchema("id", "id", FieldType.INTEGER, true, false),
                new InMemoryFieldSchema("displayName", "display_name", FieldType.STRING, false, true),
                new InMemoryFieldSchema("status", "status", FieldType.STRING, true, false)
        ));
        QuerySchema schema = new InMemoryQuerySchema(Collections.singletonList(customer), Collections.emptyList());
        DslEngine engine = DslEngine.builder().schema(schema).build();

        // 省略 select 时仅返回可展示的昵称。状态仍可用于过滤。
        SqlPlan plan = engine.query(Examples.dsl("basic/default-fields"));
        assertEquals(1, plan.columns().size());
        assertEquals("displayName", plan.columns().get(0).name());
        assertEquals("customer", plan.columns().get(0).sourceTable());
        Examples.assertResult(plan, "Alice / Bo / Dan / Amy", 4);
        assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\",\"select\":[\"status\"]}"));
    }

    /**
     * 适配已有元数据目录。此入口只开放客户表，不开放任何关联。
     */
    @Test
    void customerOnlySchema() {
        QuerySchema catalog = Examples.schema();
        QuerySchema customerOnly = new QuerySchema() {
            @Override
            public TableSchema table(String name) {
                return "customer".equals(name) ? catalog.table(name) : null;
            }

            @Override
            public RelationSchema relation(String id) {
                return null;
            }
        };
        DslEngine engine = DslEngine.builder().schema(customerOnly).build();

        assertEquals(2, engine.query(Examples.dsl("basic/projection")).columns().size());
        assertThrows(IllegalArgumentException.class, () -> engine.query(Examples.dsl("join/left")));
    }
}
