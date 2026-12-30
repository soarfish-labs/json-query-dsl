package org.jsonquerydsl.ast;

import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.BuiltinOperator;
import org.jsonquerydsl.internal.KeyPath;
import org.jsonquerydsl.internal.QueryKeys;

import java.util.List;

/**
 * 校验查询结构、条件树和列表上限。
 */
public final class QuerySpecValidator {

    private QuerySpecValidator() {
    }

    /**
     * 使用默认查询列表上限校验结构化查询。
     */
    public static void validate(QuerySpec spec) {
        validate(spec, QueryLimits.defaults());
    }

    /**
     * 使用给定查询列表上限校验结构化查询的标识符、列表项和条件树。
     */
    public static void validate(QuerySpec spec, QueryLimits limits) {
        checkRequiredText(QueryKeys.QUERY_PATH, QueryKeys.TABLE, spec.table());
        validateListLimits(spec, limits);
        checkClauses(spec);
    }

    /**
     * 构建阶段校验查询结构，列表上限由编译时使用的引擎决定。
     */
    static void validateStructure(QuerySpec spec) {
        checkRequiredText(QueryKeys.QUERY_PATH, QueryKeys.TABLE, spec.table());
        checkClauses(spec);
        validateAggregation(spec);
    }

    private static void checkClauses(QuerySpec spec) {
        checkReferences(QueryKeys.SELECT_PATH, spec.select());
        checkJoins(spec.joins());
        checkReferences(QueryKeys.GROUP_BY_PATH, spec.groupBy());
        checkReferences(QueryKeys.METRICS_PATH, spec.metrics());
        validateProjection(spec);
        checkOrders(spec.orderBy());

        if (spec.where() != null) {
            validateCondition(spec.where(), QueryKeys.WHERE_PATH);
        }
        if (spec.having() != null) {
            checkCondition(spec.having(), QueryKeys.HAVING_PATH, 1, false);
        }
    }

    /**
     * 分组和聚合后过滤都需要至少一个指标。
     */
    public static void validateAggregation(QuerySpec spec) {
        boolean aggregated = !spec.metrics().isEmpty();
        DslAssert.isTrue(aggregated || spec.groupBy().isEmpty(), DslMessages.GROUP_BY_REQUIRES_METRICS);
        DslAssert.isTrue(aggregated || spec.having() == null, DslMessages.HAVING_REQUIRES_METRICS);
    }

    /**
     * 校验请求中显式选择、指标、分组和排序列表的长度。
     */
    public static void validateListLimits(QuerySpec spec, QueryLimits limits) {
        checkListLimit(QueryKeys.SELECT_PATH, spec.select().size(), limits.maxSelectFields());
        checkListLimit(QueryKeys.METRICS_PATH, spec.metrics().size(), limits.maxMetrics());
        checkListLimit(QueryKeys.GROUP_BY_PATH, spec.groupBy().size(), limits.maxGroupBy());
        checkListLimit(QueryKeys.ORDER_BY_PATH, spec.orderBy().size(), limits.maxOrderBy());
    }

    private static void checkListLimit(String path, int actual, int limit) {
        if (actual > limit) {
            throw DslErrors.queryListLimitExceeded(path, limit, actual);
        }
    }

    /**
     * 校验必填的行过滤条件树。
     */
    public static void validateCondition(FilterNode node, String path) {
        checkCondition(node, path, 1, true);
    }

    /**
     * 校验显式投影和聚合指标互斥。
     */
    public static void validateProjection(QuerySpec spec) {
        if (!spec.select().isEmpty() && !spec.metrics().isEmpty()) {
            throw DslErrors.selectWithMetrics();
        }
    }

    /**
     * 校验连接项数量。
     */
    public static void checkJoinCount(int count) {
        if (count > QuerySpec.MAX_JOINS) {
            throw DslErrors.invalidJoins(QuerySpec.MAX_JOINS);
        }
    }

    private static void checkReferences(String path, List<String> references) {
        int index = 0;
        for (String reference : references) {
            if (reference == null) {
                throw DslErrors.nonStringArrayItem(path, index);
            }
            if (reference.trim().isEmpty()) {
                throw DslErrors.blankArrayItem(path, index);
            }
            index++;
        }
    }

    private static void checkJoins(List<JoinSpec> joins) {
        checkJoinCount(joins.size());
        int index = 0;
        for (JoinSpec join : joins) {
            String path = KeyPath.index(QueryKeys.JOINS_PATH, index);
            if (join == null) {
                throw DslErrors.nullJoinItem(path);
            }
            checkRequiredText(path, QueryKeys.RELATION, join.relation());
            checkRequiredText(path, QueryKeys.ALIAS, join.alias());
            if (join.from() != null) {
                checkRequiredText(path, QueryKeys.FROM, join.from());
            }
            index++;
        }
    }

    private static void checkOrders(List<OrderSpec> orders) {
        int index = 0;
        for (OrderSpec order : orders) {
            String path = KeyPath.index(QueryKeys.ORDER_BY_PATH, index);
            if (order == null) {
                throw DslErrors.nullOrderItem(path);
            }
            checkRequiredText(path, QueryKeys.FIELD, order.field());
            index++;
        }
    }

    private static void checkRequiredText(String path, String key, String value) {
        if (value == null) {
            throw DslErrors.missingField(path, key);
        }
        if (value.trim().isEmpty()) {
            throw DslErrors.blankField(path, key);
        }
    }

    /**
     * 校验条件深度，根节点从 1 开始。
     */
    public static void checkConditionDepth(String path, int depth) {
        if (depth > QuerySpec.MAX_DEPTH) {
            throw DslErrors.conditionDepthExceeded(path, QuerySpec.MAX_DEPTH);
        }
    }

    /**
     * 校验内置列表运算符的取值数量。
     */
    public static void checkValueCount(String path, FilterOperator operator, int count) {
        String symbol = operator.symbol();
        if (count != 2 && BuiltinOperator.BETWEEN.symbol().equalsIgnoreCase(symbol)) {
            throw DslErrors.invalidOperatorValueCount(path, symbol, 2, count);
        }
        if (BuiltinOperator.IN.symbol().equalsIgnoreCase(symbol)
                || BuiltinOperator.NOT_IN.symbol().equalsIgnoreCase(symbol)) {
            if (count == 0) {
                throw DslErrors.emptyOperatorValues(path, symbol);
            }
            if (count > QuerySpec.MAX_IN_ITEMS) {
                throw DslErrors.operatorValuesLimitExceeded(path, symbol, QuerySpec.MAX_IN_ITEMS, count);
            }
        }
    }

    private static void checkCondition(FilterNode node, String path, int depth, boolean allowExists) {
        checkConditionDepth(path, depth);
        if (node == null) {
            throw DslErrors.nullCondition(path);
        }

        List<FilterNode> children = node.children();
        switch (node.kind()) {
            case AND:
            case OR:
                if (children.isEmpty()) {
                    throw DslErrors.conditionItemsRequired(path);
                }
                break;
            case NOT:
                if (children.size() != 1 || children.get(0) == null) {
                    throw DslErrors.notItemRequired(path);
                }
                break;
            case EXISTS:
                if (!allowExists) {
                    throw DslErrors.existsRequiresWhere(path);
                }
                checkRequiredText(path, QueryKeys.RELATION, node.relation());
                if (children.size() > 1) {
                    throw DslErrors.existsWhereCount(path);
                }
                break;
            case COMPARE:
                checkComparison(node, path);
                break;
        }

        for (int i = 0; i < children.size(); i++) {
            checkCondition(children.get(i), childPath(node.kind(), path, i), depth + 1, allowExists);
        }
    }

    private static void checkComparison(FilterNode node, String path) {
        checkRequiredText(path, QueryKeys.FIELD, node.field());
        FilterOperator operator = node.operator();
        if (operator == null) {
            throw DslErrors.missingField(path, QueryKeys.OP);
        }
        String symbol = operator.symbol();
        checkRequiredText(path, QueryKeys.OP, symbol);
        BuiltinOperator builtin = BuiltinOperator.find(symbol);
        OperatorArity arity = builtin == null ? operator.arity() : builtin.arity();
        if (arity == null) {
            throw DslErrors.unknownOperator(symbol);
        }

        if (arity == OperatorArity.LIST) {
            List<Object> values = node.effectiveValues();
            checkValueCount(path, operator, values.size());
            if (node.value() == null && !node.hasValueList()) {
                throw DslErrors.operatorValuesMustBeArray(path, symbol);
            }
            int index = 0;
            for (Object value : values) {
                if (value == null) {
                    throw DslErrors.nullScalar(KeyPath.index(KeyPath.child(path, QueryKeys.VALUES), index));
                }
                index++;
            }
            return;
        }

        boolean needsValue = arity == OperatorArity.SCALAR;
        if (node.hasValueList()) {
            throw DslErrors.unexpectedOperatorValues(path, symbol, needsValue);
        }
        if (needsValue && node.value() == null) {
            throw DslErrors.operatorRequiresValue(path, symbol);
        }
        if (!needsValue && node.value() != null) {
            throw DslErrors.unexpectedOperatorValue(path, symbol);
        }
    }

    private static String childPath(FilterNode.Kind kind, String path, int index) {
        switch (kind) {
            case NOT:
                return KeyPath.child(path, QueryKeys.ITEM);
            case EXISTS:
                return KeyPath.child(path, QueryKeys.WHERE);
            default:
                return KeyPath.index(KeyPath.child(path, QueryKeys.ITEMS), index);
        }
    }
}
