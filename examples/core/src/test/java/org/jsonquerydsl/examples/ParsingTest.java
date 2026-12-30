package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.parse.spi.DefaultScalarCoercion;
import org.jsonquerydsl.parse.spi.ParseInterceptor;
import org.jsonquerydsl.parse.spi.ScalarCoercion;
import org.jsonquerydsl.parse.spi.UnknownKeyHandler;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParsingTest {

    /**
     * 解析前移除 BOM，只放行顶层 traceId，解析后补默认页大小。
     */
    @Test
    void acceptTraceIdAndSetPageDefault() {
        DslEngine engine = DslEngine.builder().schema(Examples.schema())
                .unknownKeyHandler((path, key, allowed) -> {
                    if (!"query".equals(path) || !"traceId".equals(key)) {
                        UnknownKeyHandler.REJECT.onUnknownKey(path, key, allowed);
                    }
                })
                .parseInterceptor(new ParseInterceptor() {
                    @Override
                    public String beforeParse(String text) {
                        return text.startsWith("\uFEFF") ? text.substring(1) : text;
                    }

                    @Override
                    public void afterParse(QuerySpec spec) {
                        if (spec.pageSize() == null) {
                            spec.setPageSize(50);
                        }
                    }
                })
                .build();

        QuerySpec spec = engine.parse("\uFEFF{\"table\":\"customer\",\"traceId\":\"abc\"}");
        assertEquals(50, spec.pageSize());
        assertThrows(IllegalArgumentException.class,
                () -> engine.parse("{\"table\":\"customer\",\"pageSiz\":5}"));
    }

    /**
     * 去掉所有文本参数的首尾空格，新增忽略大小写的单值比较 ieq。
     */
    @Test
    void compareCleanedTextIgnoringCase() throws SQLException {
        ScalarCoercion defaults = new DefaultScalarCoercion();
        FilterOperator ieq = new FilterOperator("ieq", OperatorArity.SCALAR);

        DslEngine engine = DslEngine.builder().schema(Examples.schema())
                .scalarCoercion((node, path) ->
                        node.isTextual() ? node.textValue().trim() : defaults.coerce(node, path))
                .operator(ieq)
                .operatorRenderer(new OperatorRenderer() {
                    @Override
                    public boolean supports(FilterOperator op) {
                        return ieq.equals(op);
                    }

                    @Override
                    public String render(String column, FilterNode node, CompileContext ctx) {
                        return "LOWER(" + column + ") = LOWER(" + ctx.bind(node.value()) + ")";
                    }
                })
                .build();

        SqlPlan plan = engine.query(Examples.dsl("custom/ieq"));
        assertTrue(plan.sql().contains("LOWER(c.city) = LOWER(?)"));
        assertEquals("shanghai", plan.parameters().get(0));
        Examples.assertResult(plan, "1 / 3", 2);
    }
}
