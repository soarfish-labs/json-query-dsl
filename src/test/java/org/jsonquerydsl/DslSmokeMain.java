package org.jsonquerydsl;

import org.jsonquerydsl.compile.SqlPlan;

/**
 * 手动验证 JSON 查询从解析到 SQL 编译的完整链路。
 */
public final class DslSmokeMain {

    public static void main(String[] args) {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .build();

        String dsl = String.join("\n",
                "{",
                "  \"table\": \"customer\",",
                "  \"select\": [\"id\", \"city\"],",
                "  \"where\": {\"type\": \"compare\", \"field\": \"age\", \"op\": \"gte\", \"value\": 18},",
                "  \"orderBy\": [\"id ASC\"],",
                "  \"pageNum\": 2,",
                "  \"pageSize\": 5",
                "}");

        SqlPlan plan = engine.query(dsl);

        System.out.println("SQL " + plan.sql());
        System.out.println("Parameters " + plan.parameters());
        System.out.println("Count SQL " + plan.countSql());
        System.out.println("Count parameters " + plan.countParameters());
    }
}
