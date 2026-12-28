package org.jsonquerydsl.ast;

/**
 * 包含符号和取值形态的不可变过滤运算符。
 */
public final class FilterOperator {

    private final String symbol;
    private final OperatorArity arity;

    public FilterOperator(String symbol, OperatorArity arity) {
        this.symbol = symbol;
        this.arity = arity;
    }

    public String symbol() {
        return symbol;
    }

    public OperatorArity arity() {
        return arity;
    }

    /**
     * 返回是否需要值列表。
     */
    public boolean isList() {
        return arity == OperatorArity.LIST;
    }

    /**
     * 是否需要标量取值。
     */
    public boolean needsValue() {
        return arity == OperatorArity.SCALAR;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FilterOperator)) {
            return false;
        }
        return symbol.equalsIgnoreCase(((FilterOperator) other).symbol);
    }

    @Override
    public int hashCode() {
        return symbol.toLowerCase(java.util.Locale.ROOT).hashCode();
    }

    @Override
    public String toString() {
        return symbol;
    }
}
