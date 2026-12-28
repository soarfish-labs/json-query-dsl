package org.jsonquerydsl.parse.spi;

import org.jsonquerydsl.ast.QuerySpec;

/**
 * 处理解析前的 DSL 文本和解析后的查询对象。
 */
public interface ParseInterceptor {

    /**
     * 返回传给下一个拦截器或解析器的 DSL 文本。
     */
    default String beforeParse(String rawDsl) {
        return rawDsl;
    }

    /**
     * 直接修改解析得到的 {@code spec}。
     */
    default void afterParse(QuerySpec spec) {
    }

    /**
     * 值越小，{@code beforeParse} 越早执行，{@code afterParse} 越晚执行。
     */
    default int order() {
        return 0;
    }
}
