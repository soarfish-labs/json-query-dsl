package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QueryBuilder;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.SQLException;

import static org.jsonquerydsl.Conditions.eq;

/**
 * 从 JSON 或 Java 构建查询，在独立的 H2 内存库执行并验证结果。
 */
class DslTest {

    // 文件名 | 当前页结果（用 / 分行） | 分页前总行数（留空表示不计数）
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "basic/projection   | 1,Alice / 2,Bo / 3,Chen / 4,Dan / 5,Amy | 5",
            "basic/page         | 104,60 / 105,30 |",
            "filter/logic       | 1,Alice / 4,Dan / 5,Amy | 3",
            "filter/lists       | 101,120 / 106,110 | 2",
            "filter/range       | 102,80 / 106,110 | 2",
            "filter/exists      | 1,Alice | 1",
            "join/left          | 1,101 / 2,103 / 2,106 / 3,104 / 4,null / 5,null | 6",
            "join/multi         | 1,101,20 / 3,104,60 | 2",
            "join/right         | 203,909 | 1",
            "aggregate/summary  | 6,4,600,100,30,200 | 1",
            "aggregate/by-city  | Beijing,310 | 1"
    })
    void run(String name, String expectedRows, Integer total) throws SQLException {
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).build();
        SqlPlan plan = engine.query(Examples.dsl(name));

        System.out.println(name);
        Examples.assertResult(plan, expectedRows, total);
    }

    /**
     * 按客户和订单 ID 降序排列活跃客户的关联行，取第 2 页。
     */
    @Test
    void fluentQuery() throws SQLException {
        DslEngine engine = DslEngine.builder().schema(Examples.schema()).build();
        QuerySpec query = QueryBuilder.from("customer")
                .select("id", "p.id")
                .leftJoin("purchases", "p")
                .where(eq("status", "ACTIVE"))
                .orderByDesc("id")
                .orderByDesc("p.id")
                .page(2, 2)
                .build();

        SqlPlan plan = engine.compile(query);
        Examples.assertResult(plan, "2,106 / 2,103", 5);
    }
}
