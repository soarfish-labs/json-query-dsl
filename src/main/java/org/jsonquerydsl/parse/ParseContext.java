package org.jsonquerydsl.parse;

import org.jsonquerydsl.parse.spi.OperatorRegistry;
import org.jsonquerydsl.parse.spi.ParseInterceptor;
import org.jsonquerydsl.parse.spi.ScalarCoercion;
import org.jsonquerydsl.parse.spi.DefaultScalarCoercion;
import org.jsonquerydsl.parse.spi.UnknownKeyHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 保存运算符、标量取值方式、未知键策略和有序的解析拦截器。
 */
public final class ParseContext {

    private final OperatorRegistry operators;
    private final ScalarCoercion scalarCoercion;
    private final UnknownKeyHandler unknownKeyHandler;
    private final List<ParseInterceptor> interceptors;

    public ParseContext(OperatorRegistry operators, ScalarCoercion scalarCoercion,
                        UnknownKeyHandler unknownKeyHandler, List<ParseInterceptor> interceptors) {
        this.operators = operators;
        this.scalarCoercion = scalarCoercion;
        this.unknownKeyHandler = unknownKeyHandler;
        List<ParseInterceptor> sorted = new ArrayList<>(interceptors);
        sorted.sort(Comparator.comparingInt(ParseInterceptor::order));
        this.interceptors = Collections.unmodifiableList(sorted);
    }

    /**
     * 使用标准运算符和默认标量转换。拒绝未知键，且不执行拦截器。
     */
    public static ParseContext defaults() {
        return new ParseContext(
                OperatorRegistry.withDefaults(),
                new DefaultScalarCoercion(),
                UnknownKeyHandler.REJECT,
                Collections.<ParseInterceptor>emptyList()
        );
    }

    public OperatorRegistry operators() {
        return operators;
    }

    public ScalarCoercion scalarCoercion() {
        return scalarCoercion;
    }

    public UnknownKeyHandler unknownKeyHandler() {
        return unknownKeyHandler;
    }

    public List<ParseInterceptor> interceptors() {
        return interceptors;
    }
}
