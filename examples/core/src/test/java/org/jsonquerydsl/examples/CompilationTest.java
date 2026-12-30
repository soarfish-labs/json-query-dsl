package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.ClauseContributor;
import org.jsonquerydsl.compile.spi.ColumnResolver;
import org.jsonquerydsl.compile.spi.CompileInterceptor;
import org.jsonquerydsl.compile.spi.MetricFunction;
import org.jsonquerydsl.compile.spi.PredicateContributor;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompilationTest {

    /**
     * 计算订单金额极差。自定义指标检查字段权限，列引用由编译器生成。
     */
    @Test
    void amountRangeMetric() throws SQLException {
        MetricFunction range = new MetricFunction() {
            @Override
            public boolean supports(String metric) {
                return "amount_range".equals(metric);
            }

            @Override
            public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
                if (!columns.fieldSchema("amount").returnable()) {
                    throw new IllegalArgumentException("金额不可返回");
                }
                String amount = columns.columnRef("amount");
                return "(MAX(" + amount + ") - MIN(" + amount + "))";
            }

            @Override
            public FieldType resultType(String metric, ColumnResolver columns) {
                return columns.fieldSchema("amount").type();
            }
        };
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).metric(range).build();

        SqlPlan plan = engine.query(Examples.dsl("custom/amount-range"));
        assertTrue(plan.sql().contains("(MAX(p.amount) - MIN(p.amount)) AS amount_range"));
        assertEquals(FieldType.DECIMAL, plan.columns().get(0).type());
        Examples.assertResult(plan, "170", 1);
    }

    /**
     * 只查昵称至少三个字符的活跃客户。普通条件用逻辑字段，SQL 函数用固定列名和绑定参数。
     */
    @Test
    void customerFilters() throws SQLException {
        FilterOperator eq = new FilterOperator("eq", OperatorArity.SCALAR);
        PredicateContributor active = (spec, table) -> "customer".equals(table.name())
                ? Collections.singletonList(FilterNode.compare("status", eq, "ACTIVE"))
                : Collections.emptyList();
        ClauseContributor nameLength = (spec, table, ctx) -> "customer".equals(table.name())
                ? "CHAR_LENGTH(c.display_name) >= " + ctx.bind(3) : null;
        DslEngine engine = DslEngine.builder().schema(Examples.schema())
                .clauseContributor(active)
                .clauseContributor(nameLength)
                .build();

        SqlPlan plan = engine.query(Examples.dsl("basic/projection"));
        assertTrue(plan.sql().contains("WHERE (c.status = ?) AND (CHAR_LENGTH(c.display_name) >= ?)"));
        assertEquals(Arrays.asList("ACTIVE", 3), plan.countParameters());
        Examples.assertResult(plan, "1,Alice / 4,Dan / 5,Amy", 3);
    }

    /**
     * 下拉列表不查总数，编译后只记录返回列数。
     */
    @Test
    void lookupInterceptor() {
        AtomicInteger columnCount = new AtomicInteger();
        CompileInterceptor lookup = new CompileInterceptor() {
            @Override
            public void beforeCompile(QuerySpec spec) {
                spec.setCountMode("NONE");
            }

            @Override
            public void afterCompile(SqlPlan plan) {
                columnCount.set(plan.columns().size());
            }
        };
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).compileInterceptor(lookup).build();

        SqlPlan plan = engine.query(Examples.dsl("basic/projection"));
        assertNull(plan.countSql());
        assertEquals(2, columnCount.get());
    }
}
