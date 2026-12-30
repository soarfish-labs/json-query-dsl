package org.jsonquerydsl.examples;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.compile.SqlPlan;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.SQLException;

/**
 * 从 JSON 到 SQL 再到结果。每个用例使用独立的 H2 内存库。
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
            "join/left          | 1,101 / 1,102 / 2,103 / 2,106 / 3,104 / 4,105 / 5,null | 7",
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
}
