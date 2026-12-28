package org.jsonquerydsl.parse.spi;

import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.internal.BuiltinOperator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 按符号注册和查找过滤运算符。
 */
public final class OperatorRegistry {

    private final Map<String, FilterOperator> bySymbol;

    public OperatorRegistry() {
        this(new LinkedHashMap<>());
    }

    private OperatorRegistry(Map<String, FilterOperator> bySymbol) {
        this.bySymbol = bySymbol;
    }

    /**
     * 创建一个预置标准运算符的注册表。
     */
    public static OperatorRegistry withDefaults() {
        OperatorRegistry registry = new OperatorRegistry();
        for (BuiltinOperator operator : BuiltinOperator.values()) {
            registry.register(new FilterOperator(operator.symbol(), operator.arity()));
        }
        return registry;
    }

    /**
     * 返回当前运算符注册项的独立只读快照。
     */
    public OperatorRegistry snapshot() {
        return new OperatorRegistry(Collections.unmodifiableMap(new LinkedHashMap<>(bySymbol)));
    }

    /**
     * 注册运算符。重复符号会抛出异常。
     */
    public OperatorRegistry register(FilterOperator operator) {
        String key = operator.symbol().toLowerCase(Locale.ROOT);
        if (bySymbol.containsKey(key)) {
            throw DslErrors.duplicateOperator(operator.symbol());
        }
        bySymbol.put(key, operator);
        return this;
    }

    /**
     * 按符号查找运算符，忽略大小写。未注册时抛出异常。
     */
    public FilterOperator resolve(String symbol) {
        FilterOperator operator = symbol == null ? null : bySymbol.get(symbol.toLowerCase(Locale.ROOT));
        if (operator == null) {
            throw DslErrors.unknownOperator(symbol);
        }
        return operator;
    }

    /**
     * 是否已注册该符号。
     */
    public boolean contains(String symbol) {
        return symbol != null && bySymbol.containsKey(symbol.toLowerCase(Locale.ROOT));
    }
}
