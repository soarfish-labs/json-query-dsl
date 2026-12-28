package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.CompileContext;
import org.jsonquerydsl.schema.TableSchema;

import java.util.Collections;
import java.util.List;

/**
 * 为 WHERE 子句提供服务端强制条件。
 */
public interface ClauseContributor {

    /**
     * 返回一段已用 {@code ?} 占位、并已通过 {@link CompileContext#bind} 绑定取值的 WHERE 片段。
     * 返回 {@code null} 或空白时，丢弃该片段的绑定参数。
     */
    String contributeWhere(QuerySpec spec, TableSchema table, CompileContext ctx);

    /**
     * 返回由编译器渲染并绑定参数的条件树。无贡献时返回空列表。
     */
    default List<FilterNode> contributePredicates(QuerySpec spec, TableSchema table) {
        return Collections.emptyList();
    }

    /**
     * 贡献顺序，值小者先并入 WHERE。
     */
    default int order() {
        return 0;
    }
}
