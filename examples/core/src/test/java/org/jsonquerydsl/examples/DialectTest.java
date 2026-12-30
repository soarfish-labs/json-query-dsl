package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.ast.PageWindow;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.compile.MySqlDialect;
import org.jsonquerydsl.compile.OracleDialect;
import org.jsonquerydsl.compile.PostgreSqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.SqlServerDialect;
import org.jsonquerydsl.compile.SqlTableNaming;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.JoinType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DialectTest {

    /**
     * 同一份全连接 DSL 切换三种方言。业务 SQL 别名不改变 DSL 中的 r.amount。
     */
    @Test
    void fullJoinWithBusinessAliases() {
        SqlTableNaming names = SqlTableNaming.provided((table, relation, suggested) ->
                relation == null ? "orders" : relation.id() + "_" + suggested);

        SqlDialect[] dialects = {new PostgreSqlDialect(), new OracleDialect(), new SqlServerDialect()};
        for (SqlDialect dialect : dialects) {
            DslEngine engine = DslEngine.builder().schema(Examples.schema())
                    .dialect(dialect)
                    .tableNaming(names)
                    .build();

            SqlPlan plan = engine.query(Examples.dsl("join/full"));
            System.out.println(plan.sql() + "  " + plan.parameters());
            assertTrue(plan.sql().contains("FULL JOIN"));
            assertTrue(plan.sql().contains("refunds_t1"));
            assertEquals("r.amount", plan.columns().get(3).name());
        }
    }

    /**
     * 改用 MySQL 的 LIMIT 偏移量, 条数 语法。绑定顺序与占位符顺序一致。
     */
    @Test
    void offsetFirstPagination() {
        MySqlDialect mysql = new MySqlDialect();
        SqlDialect dialect = new SqlDialect() {
            @Override
            public String quote(String identifier) {
                return mysql.quote(identifier);
            }

            @Override
            public boolean supportsJoinType(JoinType type) {
                return mysql.supportsJoinType(type);
            }

            @Override
            public String countExpression() {
                return mysql.countExpression();
            }

            @Override
            public String paginationClause() {
                return " LIMIT ?, ?";
            }

            @Override
            public String renderPagination(PageWindow window, CompileContext ctx) {
                ctx.bind(window.offset());
                ctx.bind(window.pageSize());
                return paginationClause();
            }
        };
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).dialect(dialect).build();

        SqlPlan plan = engine.query(Examples.dsl("basic/page"));
        assertTrue(plan.sql().endsWith(" LIMIT ?, ?"));
        assertEquals(Arrays.asList(4L, 2), plan.parameters());
    }
}
