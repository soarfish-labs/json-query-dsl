package org.jsonquerydsl;

import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlCompiler;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.parse.DslParser;

import java.util.Map;

/**
 * 查询 DSL 的解析与 SQL 编译入口。
 */
public final class DslEngine {

    private final DslParser parser;
    private final SqlCompiler compiler;

    DslEngine(DslParser parser, SqlCompiler compiler) {
        this.parser = parser;
        this.compiler = compiler;
    }

    /**
     * 创建引擎构建器。
     */
    public static DslEngineBuilder builder() {
        return new DslEngineBuilder();
    }

    /**
     * 将 DSL 文本解析为结构化查询。
     */
    public QuerySpec parse(String dsl) {
        return parser.parse(dsl);
    }

    /**
     * 将查询对象解析为 {@link QuerySpec}。
     */
    public QuerySpec parse(Map<String, Object> query) {
        return parser.parse(query);
    }

    /**
     * 将结构化查询编译为参数化 SQL 计划。
     */
    public SqlPlan compile(QuerySpec spec) {
        return compiler.compile(spec);
    }

    /**
     * 解析 DSL 文本并编译为参数化 SQL 计划。
     */
    public SqlPlan query(String dsl) {
        return compiler.compile(parser.parse(dsl));
    }
}
