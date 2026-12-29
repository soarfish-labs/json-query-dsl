package org.jsonquerydsl.examples.springboot;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.compile.SqlPlan;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 编译原始 JSON，分别绑定数据查询和计数查询的参数。
 */
@RestController
public class QueryController {

    private final DslEngine engine;
    private final JdbcTemplate jdbc;

    public QueryController(DslEngine engine, JdbcTemplate jdbc) {
        this.engine = engine;
        this.jdbc = jdbc;
    }

    @PostMapping(path = "/query", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> query(@RequestBody String dsl) {
        SqlPlan plan;
        try {
            plan = engine.query(dsl);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "Invalid query"));
        }

        List<Map<String, Object>> rows = jdbc.query(plan.sql(), (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 0; i < plan.columns().size(); i++) {
                row.put(plan.columns().get(i).name(), rs.getObject(i + 1));
            }
            return row;
        }, plan.parameters().toArray());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rows", rows);
        result.put("pageNum", plan.pageNum());
        result.put("pageSize", plan.pageSize());
        if (plan.countSql() != null) {
            result.put("total", jdbc.queryForObject(plan.countSql(), Long.class, plan.countParameters().toArray()));
        }
        return ResponseEntity.ok(result);
    }
}
