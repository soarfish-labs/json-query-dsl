package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.schema.TableSchema;

import java.util.List;

/**
 * 提供结构化 WHERE 条件，由 DSL 编译器解析字段、生成 SQL 并绑定参数。
 */
@FunctionalInterface
public interface PredicateContributor extends ClauseContributor {

    @Override
    List<FilterNode> contributePredicates(QuerySpec spec, TableSchema table);

    @Override
    default String contributeWhere(QuerySpec spec, TableSchema table, CompileContext ctx) {
        return null;
    }
}
