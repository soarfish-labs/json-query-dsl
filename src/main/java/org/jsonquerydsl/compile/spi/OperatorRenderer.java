package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.compile.CompileContext;

/**
 * 将比较节点渲染为 SQL 谓词，并通过 {@link CompileContext} 绑定取值。
 */
public interface OperatorRenderer {

    /**
     * 是否支持该运算符。
     */
    boolean supports(FilterOperator op);

    /**
     * 渲染一个完整的 SQL 谓词，取值经 {@code ctx.bind} 绑定。
     * 在条件树中组合自定义谓词时，编译器会保留该谓词的逻辑分组。
     */
    String render(String columnRef, FilterNode node, CompileContext ctx);
}
