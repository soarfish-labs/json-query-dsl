package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.error.DslErrors;

import java.util.ArrayList;
import java.util.List;

/**
 * 按绑定顺序收集单个 SQL 片段的参数。每次绑定返回 JDBC 位置占位符，超过参数上限时抛出异常。
 */
public final class CompileContext {

    /**
     * JDBC 位置占位符。
     */
    public static final String PLACEHOLDER = "?";

    private final List<Object> params = new ArrayList<>();
    /**
     * 由强制条件贡献者和用户子查询共用的顺序表别名分配器。
     */
    private java.util.function.Supplier<String> aliasAllocator;

    /**
     * 设置顺序表别名分配器。未配置时，{@link #nextTableAlias()} 返回 {@code null}。
     */
    public void tableAliasAllocator(java.util.function.Supplier<String> allocator) {
        this.aliasAllocator = allocator;
    }

    /**
     * 返回下一个顺序表别名。未配置分配器时返回 {@code null}。
     */
    public String nextTableAlias() {
        return aliasAllocator == null ? null : aliasAllocator.get();
    }

    /**
     * 绑定一个取值并返回其占位符。
     */
    public String bind(Object value) {
        if (params.size() >= QuerySpec.MAX_PARAMS) {
            throw DslErrors.parameterLimitExceeded(QuerySpec.MAX_PARAMS, params.size());
        }
        params.add(value);
        return PLACEHOLDER;
    }

    /**
     * 已绑定参数（有序）。
     */
    public List<Object> params() {
        return params;
    }

    /**
     * 已绑定参数个数。
     */
    public int size() {
        return params.size();
    }
}
