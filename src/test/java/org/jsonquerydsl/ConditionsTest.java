package org.jsonquerydsl;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("compile")
class ConditionsTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @Test
    void preservesOperatorSemanticsAndNativeValues() {
        Timestamp start = Timestamp.valueOf("2025-04-01 00:00:00");
        Timestamp end = Timestamp.valueOf("2025-05-01 00:00:00");
        BigDecimal minimum = new BigDecimal("25.50");
        SqlPlan plan = compile(Conditions.and(
                Conditions.eq("city", "Paris"), Conditions.neq("id", 7),
                Conditions.gte("createTime", start), Conditions.lt("createTime", end),
                Conditions.lte("age", 60), Conditions.like("customerName", "A%"),
                Conditions.exists(QuerySchemaFixture.RELATION, Conditions.gt("amount", minimum))
        ));

        assertEquals("SELECT COUNT(1) FROM customer t WHERE (t.city = ? AND t.id <> ? "
                + "AND t.create_time >= ? AND t.create_time < ? AND t.age <= ? AND t.customer_name LIKE ? "
                + "AND EXISTS (SELECT 1 FROM purchase t1 WHERE t1.customer_id = t.id AND (t1.amount > ?)))",
                plan.countSql());
        assertEquals(Arrays.asList("Paris", 7, start, end, 60, "A%", minimum), plan.countParameters());
    }

    @Test
    void groupsPredicatesWithoutBindingNullChecksOrBareExists() {
        SqlPlan plan = compile(Conditions.and(
                Conditions.or(Conditions.isNull("city"), Conditions.isNotNull("customerName")),
                Conditions.not(Conditions.exists(QuerySchemaFixture.RELATION)),
                Conditions.between("age", 18, 40)
        ));

        assertEquals("SELECT COUNT(1) FROM customer t WHERE ((t.city IS NULL OR t.customer_name IS NOT NULL) "
                + "AND NOT (EXISTS (SELECT 1 FROM purchase t1 WHERE t1.customer_id = t.id)) "
                + "AND t.age BETWEEN ? AND ?)", plan.countSql());
        assertEquals(Arrays.asList(18, 40), plan.countParameters());
    }

    @Test
    void snapshotsInputArraysAndCollectionsInIterationOrder() {
        Object[] ids = {4, 2};
        List<Integer> ages = new ArrayList<>(Arrays.asList(21, 18));
        FilterNode[] items = {
                Conditions.in("id", ids), Conditions.notIn("age", ages),
                Conditions.in("age", ages), Conditions.notIn("id", ids)
        };
        FilterNode filter = Conditions.and(items);
        ids[0] = 1;
        ages.clear();
        items[0] = null;

        SqlPlan plan = compile(filter);
        assertEquals("SELECT COUNT(1) FROM customer t WHERE (t.id IN (?, ?) AND t.age NOT IN (?, ?) "
                + "AND t.age IN (?, ?) AND t.id NOT IN (?, ?))", plan.countSql());
        assertEquals(Arrays.asList(4, 2, 21, 18, 21, 18, 4, 2), plan.countParameters());
    }

    @Test
    void reportsInvalidInputThroughTheQueryValidator() {
        assertInvalid(Conditions.and((FilterNode[]) null), "query.where.items must be a non-empty array.");
        assertInvalid(Conditions.in("id", (Object[]) null), "query.where.values must not be empty for operator \"in\".");
        assertInvalid(Conditions.notIn("id", (Collection<?>) null),
                "query.where.values must not be empty for operator \"not_in\".");
        assertInvalid(Conditions.between("age", 18, null), "query.where.values[1] must not be null.");
        assertInvalid(Conditions.eq("city", null), "query.where requires \"value\" for operator \"eq\".");
    }

    private void assertInvalid(FilterNode condition, String message) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> compile(condition)).getMessage());
    }

    private SqlPlan compile(FilterNode filter) {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(filter);
        return engine.compile(spec);
    }
}
