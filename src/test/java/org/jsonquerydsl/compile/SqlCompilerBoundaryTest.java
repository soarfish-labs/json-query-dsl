package org.jsonquerydsl.compile;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.ast.ResultColumn;
import org.jsonquerydsl.schema.JoinType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.jsonquerydsl.QuerySchemaFixture.CUSTOMER_DEFAULT_SELECT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("compile")
class SqlCompilerBoundaryTest {

    private final DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).build();

    @Test
    @DisplayName("Rejects a null query specification")
    void compile_nullQuerySpec_throwsIllegalArgumentException() {
        assertEquals("The query definition is required.",
                assertThrows(IllegalArgumentException.class, () -> engine.compile(null)).getMessage());
    }

    @Test
    @DisplayName("Keeps read-only snapshots of SQL parameters and result columns")
    void sqlPlan_callerListsChange_preservesOriginalValuesAndOrder() {
        ResultColumn id = new ResultColumn("id", "id", false, FieldType.INTEGER);
        ResultColumn status = new ResultColumn("status", "status", false, FieldType.STRING);
        List<Object> parameters = new ArrayList<>(Arrays.asList("ACTIVE", null, 20, 0L));
        List<Object> countParameters = new ArrayList<>(Arrays.asList("ACTIVE", null));
        List<ResultColumn> columns = new ArrayList<>(Arrays.asList(id, status));
        SqlPlan plan = new SqlPlan("SELECT id, status FROM customer WHERE status = ? AND city = ? LIMIT ? OFFSET ?",
                "SELECT COUNT(1) FROM customer WHERE status = ? AND city = ?",
                parameters, countParameters, columns, false, 1, 20, null);

        parameters.set(0, "CLOSED");
        countParameters.clear();
        Collections.reverse(columns);

        assertEquals(Arrays.asList("ACTIVE", null, 20, 0L), plan.parameters());
        assertEquals(Arrays.asList("ACTIVE", null), plan.countParameters());
        assertEquals(Arrays.asList(id, status), plan.columns());
        assertThrows(UnsupportedOperationException.class, () -> plan.parameters().set(0, "CLOSED"));
        assertThrows(UnsupportedOperationException.class, () -> plan.countParameters().clear());
        assertThrows(UnsupportedOperationException.class, () -> plan.columns().clear());
    }

    @Test
    @DisplayName("Restores the default projection when optional lists are cleared")
    void compile_optionalListsCleared_usesDefaultProjection() {
        QuerySpec spec = engine.parse("{\"table\":\"customer\",\"select\":[\"age\"],\"orderBy\":[\"age\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\"}]}");
        spec.setGroupBy(Collections.singletonList("city"));
        spec.setMetrics(Collections.singletonList("record_count"));
        spec.setSelect(null);
        spec.setJoins(null);
        spec.setGroupBy(null);
        spec.setMetrics(null);
        spec.setOrderBy(null);

        assertEquals(CUSTOMER_DEFAULT_SELECT + " LIMIT ? OFFSET ?", engine.compile(spec).sql());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    @DisplayName("Uses the schema's default join type when the query leaves it unspecified")
    void compile_missingJoinType_usesSchemaDefault(String joinType) {
        DslEngine innerJoinEngine = DslEngine.builder().schema(QuerySchemaFixture.build("t", JoinType.INNER)).build();
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.joins().add(new JoinSpec(QuerySchemaFixture.RELATION, null, null, joinType));
        spec.setSelect(Collections.singletonList(QuerySchemaFixture.RELATION + ".amount"));

        assertEquals("SELECT t1.amount AS \"customer_purchases.amount\" FROM customer t "
                + "INNER JOIN purchase t1 ON t.id = t1.customer_id LIMIT ? OFFSET ?", innerJoinEngine.compile(spec).sql());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"joins\":[{\"relation\":\"missing\",\"alias\":\"p\"}] | Relation \"missing\" was not found.",
            "\"select\":[\"missing.id\"] | Field \"missing.id\" was not found.",
            "\"metrics\":[\"count_distinct:\"] | Unsupported metric \"count_distinct:\"."
    })
    @DisplayName("Reports unresolved relation, field, and metric references")
    void query_unresolvedReferences_reportsSpecificError(String attribute, String message) {
        String dsl = "{\"table\":\"customer\"," + attribute + "}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.query(dsl)).getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"relation\":\"customer_purchases\"},{\"relation\":\"customer_purchases\"}"
                    + " | Join reference \"customer_purchases\" is already in use.",
            "{\"relation\":\"customer_purchases\",\"alias\":\"root\"} | Join reference \"root\" is already in use.",
            "{\"relation\":\"customer_purchases\",\"alias\":\"t\"} | Join reference \"t\" is already in use.",
            "{\"relation\":\"customer_purchases\",\"alias\":\"p\"},"
                    + "{\"relation\":\"customer_purchases\",\"from\":\"p\"}"
                    + " | Join source \"p\" for relation \"customer_purchases\" refers to table \"purchase\". Expected \"customer\"."
    })
    @DisplayName("Rejects duplicate join references and source tables that do not match the relation")
    void query_conflictingJoinReferences_reportsSpecificError(String joins, String message) {
        String dsl = "{\"table\":\"customer\",\"joins\":[" + joins + "]}";

        assertEquals(message, assertThrows(IllegalArgumentException.class, () -> engine.query(dsl)).getMessage());
    }

    @Test
    @DisplayName("Uses the first page with one row when page values are below the minimum")
    void compile_pageValuesBelowMinimum_usesFirstPageWithOneRow() {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setPageNum(0);
        spec.setPageSize(-1);
        SqlPlan plan = engine.compile(spec);

        assertEquals(1, plan.pageNum());
        assertEquals(1, plan.pageSize());
        assertEquals(Arrays.asList(1, 0L), plan.parameters());
        assertNull(plan.pageNote());
    }

    @Test
    @DisplayName("Caps the page number before calculating the offset")
    void compile_pageNumberAboveLimit_capsPageNumberBeforeOffset() {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setPageNum(PageWindow.MAX_PAGE_NUM + 2);
        spec.setPageSize(1);
        SqlPlan plan = engine.compile(spec);

        assertEquals(PageWindow.MAX_PAGE_NUM, plan.pageNum());
        assertEquals(Arrays.asList(1, PageWindow.MAX_PAGE_NUM - 1L), plan.parameters());
    }

    @Test
    @DisplayName("Accepts the maximum page offset and rejects larger offsets")
    void compile_pageOffsetAtOrAboveLimit_enforcesMaximumOffset() {
        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setPageSize(PageWindow.MAX_PAGE_SIZE);
        int lastPage = (int) (PageWindow.MAX_OFFSET / PageWindow.MAX_PAGE_SIZE) + 1;
        spec.setPageNum(lastPage);

        assertEquals(Arrays.asList(PageWindow.MAX_PAGE_SIZE, PageWindow.MAX_OFFSET), engine.compile(spec).parameters());

        spec.setPageNum(lastPage + 1);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.compile(spec));
        assertEquals("The page offset exceeds " + PageWindow.MAX_OFFSET + ". Reduce pageNum or pageSize.",
                error.getMessage());
    }

    @Test
    @DisplayName("Counts LIMIT and OFFSET toward the total parameter budget")
    void compile_filterParametersNearLimit_countsPaginationParameters() {
        int filterCount = QuerySpec.MAX_PARAMS - 2;
        SqlPlan plan = engine.compile(queryWithFilterParameters(filterCount));

        assertEquals(QuerySpec.MAX_PARAMS, plan.parameters().size());
        assertEquals(Collections.nCopies(filterCount, 18), plan.countParameters());
        assertEquals(Arrays.asList(20, 0L), plan.parameters().subList(filterCount, QuerySpec.MAX_PARAMS));

        QuerySpec overBudget = queryWithFilterParameters(filterCount + 1);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.compile(overBudget));
        assertEquals("The limit of " + QuerySpec.MAX_PARAMS + " bound parameters has been reached (current count "
                + (QuerySpec.MAX_PARAMS + 1) + ").", error.getMessage());
    }

    @Test
    @DisplayName("Rejects additional bindings once a clause reaches the parameter limit")
    void compile_clauseParameterCountAboveLimit_rejectsExcessBindings() {
        QuerySpec overBudget = queryWithFilterParameters(QuerySpec.MAX_PARAMS + 1);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> engine.compile(overBudget));

        assertEquals("The limit of " + QuerySpec.MAX_PARAMS + " bound parameters has been reached (current count "
                + QuerySpec.MAX_PARAMS + ").", error.getMessage());
    }

    private static QuerySpec queryWithFilterParameters(int count) {
        FilterOperator in = new FilterOperator("in", OperatorArity.LIST);
        List<FilterNode> conditions = new ArrayList<>();
        for (int remaining = count; remaining > 0; remaining -= QuerySpec.MAX_IN_ITEMS) {
            int size = Math.min(remaining, QuerySpec.MAX_IN_ITEMS);
            conditions.add(FilterNode.compareList("age", in, Collections.nCopies(size, 18)));
        }

        QuerySpec spec = new QuerySpec();
        spec.setTable(QuerySchemaFixture.CUSTOMER);
        spec.setWhere(FilterNode.and(conditions));
        return spec;
    }
}
