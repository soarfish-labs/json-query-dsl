package org.jsonquerydsl.internal;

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
            operators.put(operator.symbol, operator);
        }
        BY_SYMBOL = Collections.unmodifiableMap(operators);
    }

    private final String symbol;
    private final OperatorArity arity;

    BuiltinOperator(String symbol, OperatorArity arity) {
        this.symbol = symbol;
        this.arity = arity;
    }

    /**
     * 按名称查找内置运算符，忽略大小写。未匹配时返回 {@code null}。
     */
    public static BuiltinOperator find(String symbol) {
        return BY_SYMBOL.get(symbol.toLowerCase(Locale.ROOT));
    }

    public String symbol() {
        return symbol;
    }

    public OperatorArity arity() {
        return arity;
    }
}
