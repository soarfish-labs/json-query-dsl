package org.jsonquerydsl.compile;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryRelationSchema;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("compile")
class CompositeRelationTest {

    private static final String QUERY = "{\"table\":\"customer\",\"select\":[\"id\"],"
            + "\"joins\":[{\"relation\":\"purchases\",\"alias\":\"p\"}]";
    private static final RelationCondition KEY = RelationCondition.columns("id", "customer_id");

    @Test
    void qualifiesBothKeysAndBindsFixedValuesForEachTableInstance() {
        DslEngine engine = DslEngine.builder().dialect(new SqlServerDialect()).schema(schema(Arrays.asList(
                RelationCondition.fixed("status", "O'Brien"), KEY,
                RelationCondition.columns("tenant", "tenant_id"), RelationCondition.fixed("deleted", false)
        ))).build();
        SqlPlan plan = engine.query(QUERY + ",\"where\":{\"type\":\"exists\",\"relation\":\"purchases\"},"
                + "\"countMode\":\"NONE\",\"pageSize\":5}");

        assertTrue(plan.sql().contains("ON [t1].[status] = ? AND [t].[id] = [t1].[customer_id] "
                + "AND [t].[tenant] = [t1].[tenant_id] AND [t1].[deleted] = ?"), plan::sql);
        assertTrue(plan.sql().contains("WHERE [t2].[status] = ? AND [t2].[customer_id] = [t].[id] "
                + "AND [t2].[tenant_id] = [t].[tenant] AND [t2].[deleted] = ?"), plan::sql);
        assertEquals(Arrays.asList("O'Brien", false, "O'Brien", false, 0L, 5), plan.parameters());
        assertNull(plan.countSql());
        assertTrue(plan.countParameters().isEmpty());
    }

    @Test
    void usesTheConfiguredRendererForJoinAndWhereInBindingOrder() {
        OperatorRenderer numbered = new OperatorRenderer() {
            private int index;

            @Override
            public boolean supports(FilterOperator operator) {
                return "eq".equals(operator.symbol());
            }

            @Override
            public String render(String column, FilterNode node, CompileContext ctx) {
                ctx.bind(node.value());
                return column + " = :p" + index++;
            }
        };
        DslEngine engine = DslEngine.builder().operatorRenderer(numbered)
                .schema(schema(Arrays.asList(KEY, RelationCondition.fixed("deleted", 0)))).build();
        SqlPlan plan = engine.query(QUERY + ",\"where\":{\"type\":\"compare\",\"field\":\"id\","
                + "\"op\":\"eq\",\"value\":17}}");

        assertEquals("SELECT COUNT(1) FROM customer t LEFT JOIN purchase t1 ON t.id = t1.customer_id "
                + "AND (t1.deleted = :p0) WHERE (t.id = :p1)", plan.countSql());
        assertEquals(Arrays.asList(0, 17), plan.countParameters());
        assertEquals(Arrays.asList(0, 17, 20, 0L), plan.parameters());
    }

    @Test
    void includesJoinValuesAndPaginationInTheParameterLimit() {
        List<RelationCondition> on = new ArrayList<>(Collections.nCopies(QuerySpec.MAX_PARAMS - 1,
                RelationCondition.fixed("deleted", 0)));
        on.add(KEY);
        DslEngine engine = DslEngine.builder().schema(schema(on)).build();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.query(QUERY + "}"));
        assertTrue(error.getMessage().contains("current count " + (QuerySpec.MAX_PARAMS + 1)), error::getMessage);
    }

    private static QuerySchema schema(List<RelationCondition> on) {
        QuerySchema base = QuerySchemaFixture.build();
        InMemoryRelationSchema purchases = new InMemoryRelationSchema("purchases", "customer", "purchase",
                on, Cardinality.ONE_TO_MANY, JoinType.LEFT);
        return new InMemoryQuerySchema(Arrays.asList(base.table("customer"), base.table("purchase")),
                Collections.singletonList(purchases));
    }
}
