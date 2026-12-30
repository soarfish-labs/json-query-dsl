package org.jsonquerydsl.internal;

import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.OperatorArity;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 内置过滤运算符的名称和取值形态。
 */
public enum BuiltinOperator {
    EQ("eq", OperatorArity.SCALAR),
    NEQ("neq", OperatorArity.SCALAR),
    GT("gt", OperatorArity.SCALAR),
    GTE("gte", OperatorArity.SCALAR),
    LT("lt", OperatorArity.SCALAR),
    LTE("lte", OperatorArity.SCALAR),
    LIKE("like", OperatorArity.SCALAR),
    IN("in", OperatorArity.LIST),
    NOT_IN("not_in", OperatorArity.LIST),
    BETWEEN("between", OperatorArity.LIST),
    IS_NULL("is_null", OperatorArity.NONE),
    IS_NOT_NULL("is_not_null", OperatorArity.NONE);

    private static final Map<String, BuiltinOperator> BY_SYMBOL;

    static {
        Map<String, BuiltinOperator> operators = new HashMap<>();
        for (BuiltinOperator operator : values()) {
            operators.put(operator.symbol(), operator);
        }
        BY_SYMBOL = Collections.unmodifiableMap(operators);
    }

    private final FilterOperator operator;

    BuiltinOperator(String symbol, OperatorArity arity) {
        this.operator = new FilterOperator(symbol, arity);
    }

    /**
     * 按名称查找内置运算符，忽略大小写。未匹配时返回 {@code null}。
     */
    public static BuiltinOperator find(String symbol) {
        return BY_SYMBOL.get(symbol.toLowerCase(Locale.ROOT));
    }

    public String symbol() {
        return operator.symbol();
    }

    public OperatorArity arity() {
        return operator.arity();
    }

    /**
     * JSON 解析与 Java 条件构造共用的不可变运算符。
     */
    public FilterOperator operator() {
        return operator;
    }
}
