package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.QuerySpecValidator;
import org.jsonquerydsl.compile.spi.OperatorRenderer;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.internal.BuiltinOperator;
import org.jsonquerydsl.internal.QueryKeys;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * 将内置比较运算符渲染为 SQL，并通过 {@link CompileContext#bind} 绑定取值。
 */
public final class DefaultOperatorRenderer implements OperatorRenderer {

    private static final Map<BuiltinOperator, String> SQL_OPERATORS;

    static {
        Map<BuiltinOperator, String> operators = new EnumMap<>(BuiltinOperator.class);
        operators.put(BuiltinOperator.EQ, "=");
        operators.put(BuiltinOperator.NEQ, "<>");
        operators.put(BuiltinOperator.GT, ">");
        operators.put(BuiltinOperator.GTE, ">=");
        operators.put(BuiltinOperator.LT, "<");
        operators.put(BuiltinOperator.LTE, "<=");
        operators.put(BuiltinOperator.LIKE, "LIKE");
        operators.put(BuiltinOperator.IN, "IN");
        operators.put(BuiltinOperator.NOT_IN, "NOT IN");
        operators.put(BuiltinOperator.BETWEEN, "BETWEEN");
        operators.put(BuiltinOperator.IS_NULL, "IS NULL");
        operators.put(BuiltinOperator.IS_NOT_NULL, "IS NOT NULL");
        SQL_OPERATORS = Collections.unmodifiableMap(operators);
    }

    @Override
    public boolean supports(FilterOperator op) {
        return SQL_OPERATORS.containsKey(BuiltinOperator.find(op.symbol()));
    }

    @Override
    public String render(String columnRef, FilterNode node, CompileContext ctx) {
        String symbol = node.operator().symbol();
        BuiltinOperator operator = BuiltinOperator.find(symbol);
        String sqlOperator = SQL_OPERATORS.get(operator);
        if (sqlOperator == null) {
            throw DslErrors.unknownOperator(symbol.toLowerCase(Locale.ROOT));
        }

        String comparison = columnRef + " " + sqlOperator;
        switch (operator.arity()) {
            case SCALAR:
                return comparison + " " + ctx.bind(node.value());
            case LIST:
                return renderList(comparison, operator, node, ctx);
            case NONE:
                return comparison;
            default:
                throw DslErrors.unknownOperator(operator.symbol());
        }
    }

    private static String renderList(String comparison, BuiltinOperator operator, FilterNode node, CompileContext ctx) {
        List<Object> values = node.effectiveValues();
        QuerySpecValidator.checkValueCount(QueryKeys.CONDITION, node.operator(), values.size());
        if (operator == BuiltinOperator.BETWEEN) {
            return comparison + " " + ctx.bind(values.get(0)) + " AND " + ctx.bind(values.get(1));
        }

        StringJoiner placeholders = new StringJoiner(", ");
        for (Object value : values) {
            placeholders.add(ctx.bind(value));
        }
        return comparison + " (" + placeholders + ")";
    }
}
