package org.jsonquerydsl;

import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.ast.ResultColumn;
import org.jsonquerydsl.compile.SqlPlan;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.jsonquerydsl.Conditions.eq;
import static org.jsonquerydsl.Conditions.exists;
import static org.jsonquerydsl.Conditions.gt;
import static org.jsonquerydsl.Conditions.gte;
import static org.jsonquerydsl.Conditions.or;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("compile")
class QueryBuilderParityTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @Test
    void repeatedWhereKeepsTheOrGroupTogether() {
        QuerySpec query = QueryBuilder.from("customer")
                .leftJoin("customer_purchases", "p")
                .select("id", "p.amount")
                .where(or(eq("city", "Paris"), eq("city", "Oslo")))
                .where(gte("p.amount", 20))
                .orderByDesc("id")
                .build();

        assertEquivalent(query, "{\"table\":\"customer\",\"select\":[\"id\",\"p.amount\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"type\":\"LEFT\"}],"
                + "\"where\":{\"type\":\"and\",\"items\":[{\"type\":\"or\",\"items\":["
                + "{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Paris\"},"
                + "{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Oslo\"}]},"
                + "{\"type\":\"compare\",\"field\":\"p.amount\",\"op\":\"gte\",\"value\":20}]},"
                + "\"orderBy\":[\"id DESC\"]}");
    }

    @Test
    void groupedPageBindsWhereAndHavingBeforePagination() {
        QuerySpec query = QueryBuilder.from("customer")
                .innerJoin("customer_purchases", "p")
                .where(gte("age", 18))
                .groupBy("city")
                .metrics("sum:p.amount", "count_distinct:id")
                .having(gt("sum:p.amount", 100))
                .orderByDesc("sum:p.amount")
                .orderByAsc("city")
                .page(3, 5)
                .build();

        assertEquivalent(query, "{\"table\":\"customer\","
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"type\":\"INNER\"}],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"groupBy\":[\"city\"],\"metrics\":[\"sum:p.amount\",\"count_distinct:id\"],"
                + "\"having\":{\"type\":\"compare\",\"field\":\"sum:p.amount\",\"op\":\"gt\",\"value\":100},"
                + "\"orderBy\":[\"sum:p.amount DESC\",\"city\"],\"pageNum\":3,\"pageSize\":5}");
    }

    @Test
    void nestedExistsCanOmitTheCountQuery() {
        QuerySpec query = QueryBuilder.from("customer")
                .select("id")
                .where(exists(" customer_purchases ", exists("purchase.customer", eq(" city ", "Oslo"))))
                .withoutCount()
                .build();

        assertEquivalent(query, "{\"table\":\"customer\",\"select\":[\"id\"],\"countMode\":\"NONE\","
                + "\"where\":{\"type\":\"exists\",\"relation\":\"customer_purchases\","
                + "\"where\":{\"type\":\"exists\",\"relation\":\"purchase.customer\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"city\",\"op\":\"eq\",\"value\":\"Oslo\"}}}}");
    }

    private void assertEquivalent(QuerySpec query, String json) {
        SqlPlan expected = engine.query(json);
        SqlPlan actual = engine.compile(query);
        assertEquals(expected.sql(), actual.sql());
        assertEquals(expected.parameters(), actual.parameters());
        assertEquals(expected.countSql(), actual.countSql());
        assertEquals(expected.countParameters(), actual.countParameters());
        assertEquals(expected.aggregated(), actual.aggregated());
        assertEquals(expected.pageNum(), actual.pageNum());
        assertEquals(expected.pageSize(), actual.pageSize());
        assertEquals(expected.columns().size(), actual.columns().size());
        for (int i = 0; i < expected.columns().size(); i++) {
            ResultColumn column = expected.columns().get(i);
            ResultColumn result = actual.columns().get(i);
            assertEquals(column.name(), result.name());
            assertEquals(column.type(), result.type());
            assertEquals(column.sourceTable(), result.sourceTable());
            assertEquals(column.sourceField(), result.sourceField());
        }
    }
}
