package org.jsonquerydsl;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.PostgreSqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.schema.JoinType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.jsonquerydsl.Conditions.eq;
import static org.jsonquerydsl.Conditions.exists;
import static org.jsonquerydsl.Conditions.gt;
import static org.jsonquerydsl.Conditions.in;
import static org.jsonquerydsl.Conditions.lt;
import static org.jsonquerydsl.QuerySchemaFixture.PURCHASE_CUSTOMER;
import static org.jsonquerydsl.QuerySchemaFixture.RELATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("compile")
class QueryBuilderTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @Test
    void buildsIndependentQueriesAndPreservesCallerValues() {
        String[] fields = {" id "};
        FilterNode original = in(" city ", " Paris ", "Oslo");
        QueryBuilder builder = QueryBuilder.from(" customer ").select(fields)
                .where(original).where(gt("age", 18)).orderByAsc("city", "id").page(1, 10);
        fields[0] = "age";
        QuerySpec first = builder.build();
        QuerySpec second = builder.select("age").leftJoin(RELATION).where(lt("age", 40))
                .orderByDesc("age").page(2, 5).withoutCount().build();

        assertEquals(Collections.singletonList("id"), first.select());
        assertTrue(first.joins().isEmpty());
        assertEquals(2, first.orderBy().size());
        assertEquals(Arrays.asList(" Paris ", "Oslo", 18, 10, 0L), engine.compile(first).parameters());
        first.where().children().get(0).values().clear();
        first.where().children().clear();
        first.select().clear();
        assertEquals(Arrays.asList("id", "age"), second.select());
        assertEquals(Arrays.asList(" Paris ", "Oslo", 18, 40, 5, 5L), engine.compile(second).parameters());
        assertNull(engine.compile(second).countSql());
        second.joins().clear();
        second.orderBy().clear();
        assertEquals(1, builder.build().joins().size());
        assertEquals(3, builder.build().orderBy().size());
        assertEquals(Arrays.asList(" Paris ", "Oslo"), original.values());
    }

    @Test
    void resolvesDefaultJoinAndExplicitMultiLevelSource() {
        DslEngine inner = DslEngine.builder().schema(QuerySchemaFixture.build("t", JoinType.INNER)).build();
        QuerySpec query = QueryBuilder.from("customer").join(RELATION)
                .join(PURCHASE_CUSTOMER, "buyer", RELATION, JoinType.LEFT)
                .select("buyer.id").build();

        assertTrue(inner.compile(query).sql().contains("INNER JOIN purchase t1 ON t.id = t1.customer_id "
                + "LEFT JOIN customer t2 ON t1.customer_id = t2.id"));
    }

    @Test
    void preservesJoinTypesAndChecksDialectAtCompileTime() {
        QuerySpec query = QueryBuilder.from("customer").innerJoin(RELATION)
                .rightJoin(RELATION, "r").fullJoin(RELATION, "f").build();
        assertThrows(IllegalArgumentException.class, () -> engine.compile(query));

        DslEngine postgres = DslEngine.builder().schema(QuerySchemaFixture.build())
                .dialect(new PostgreSqlDialect()).build();
        String sql = postgres.compile(query).sql();
        assertTrue(sql.contains("INNER JOIN"));
        assertTrue(sql.contains("RIGHT JOIN"));
        assertTrue(sql.contains("FULL JOIN"));
        JoinSpec right = QueryBuilder.from("customer").rightJoin(RELATION).build().joins().get(0);
        assertEquals(RELATION, right.alias());
        assertEquals(RELATION, QueryBuilder.from("customer").fullJoin(RELATION).build().joins().get(0).alias());
    }

    @Test
    void combinesHavingAndKeepsIndependentGroupAndMetricLists() {
        QueryBuilder builder = QueryBuilder.from("customer").groupBy("city").metrics("sum:age")
                .having(gt("sum:age", 10)).having(lt("sum:age", 90));
        QuerySpec first = builder.build();
        first.having().children().clear();
        first.groupBy().clear();
        first.metrics().clear();

        SqlPlan plan = engine.compile(builder.build());
        assertEquals(Arrays.asList(10, 90), plan.countParameters());
        assertTrue(plan.countSql().contains("GROUP BY t.city HAVING"));
    }

    @Test
    void honorsEngineLimitsIncludingLimitsLargerThanTheDefaults() {
        QueryBuilder builder = QueryBuilder.from("customer");
        for (int i = 0; i <= QuerySpec.MAX_ORDER_BY; i++) {
            builder.orderByAsc("id");
        }
        QuerySpec query = builder.build();
        assertThrows(IllegalArgumentException.class, () -> engine.compile(query));
        DslEngine expanded = DslEngine.builder().schema(QuerySchemaFixture.build())
                .queryLimits(QueryLimits.defaults().withMaxOrderBy(QuerySpec.MAX_ORDER_BY + 1)).build();
        assertEquals(20, expanded.compile(query).pageSize());
        assertThrows(IllegalArgumentException.class,
                () -> engine.compile(QueryBuilder.from("customer").select("unknown").build()));
    }

    @Test
    void acceptsProgrammaticOperatorsWithBoundValues() {
        FilterOperator operator = new FilterOperator("ieq", OperatorArity.SCALAR);
        DslEngine custom = DslEngine.builder().schema(QuerySchemaFixture.build()).operator(operator)
                .operatorRenderer(new OperatorRenderer() {
                    @Override
                    public boolean supports(FilterOperator candidate) {
                        return operator.equals(candidate);
                    }

                    @Override
                    public String render(String column, FilterNode node, CompileContext ctx) {
                        return "LOWER(" + column + ") = LOWER(" + ctx.bind(node.value()) + ")";
                    }
                }).build();
        QuerySpec query = QueryBuilder.from("customer")
                .where(FilterNode.compare("customerName", operator, "O'Brien")).build();

        SqlPlan plan = custom.compile(query);
        assertTrue(plan.sql().contains("LOWER(t.customer_name) = LOWER(?)"));
        assertEquals(Collections.singletonList("O'Brien"), plan.countParameters());
    }

    @Test
    void rejectsMalformedQueriesBeforeCompilation() {
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from(" ").build());
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").select(" ").build());
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").select((String[]) null));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").orderByAsc((String[]) null));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").page(0, 10));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").page(1, -1));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").where(null));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").having(null));
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").where(eq("id", null)).build());
        assertThrows(IllegalArgumentException.class, () -> QueryBuilder.from("customer").groupBy("city").build());
        assertThrows(IllegalArgumentException.class,
                () -> QueryBuilder.from("customer").having(gt("record_count", 0)).build());
        assertThrows(IllegalArgumentException.class,
                () -> QueryBuilder.from("customer").metrics("record_count").having(exists(RELATION)).build());
        assertThrows(IllegalArgumentException.class,
                () -> QueryBuilder.from("customer").select("id").metrics("record_count").build());
    }
}
