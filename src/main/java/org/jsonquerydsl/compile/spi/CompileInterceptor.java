package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.compile.SqlPlan;

/**
 * 提供编译前后的回调。
 */
public interface CompileInterceptor {

    /**
     * 编译开始前回调。
     */
    default void beforeCompile(QuerySpec spec) {
    }

    /**
     * 编译完成后回调，携带产出的参数化计划。
     */
    default void afterCompile(SqlPlan plan) {
    }

    /**
     * 链内顺序，值小者先执行 {@code beforeCompile}、后执行 {@code afterCompile}。
     */
    default int order() {
        return 0;
    }
}
