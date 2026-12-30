package org.jsonquerydsl.parse;

import com.fasterxml.jackson.databind.JsonNode;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.QuerySpecValidator;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.internal.KeyPath;
import org.jsonquerydsl.internal.QueryKeys;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 将 {@link JsonNode} 解析为 {@link FilterNode}。
 */
public final class FilterNodeParser {

    private static final Map<String, FilterNode.Kind> KINDS = new HashMap<>();

    static {
        for (FilterNode.Kind kind : FilterNode.Kind.values()) {
            KINDS.put(kind.name().toLowerCase(Locale.ROOT), kind);
        }
    }

    private FilterNodeParser() {
    }

    /**
     * 解析可选条件树。属性缺失或显式为 {@code null} 时返回 {@code null}。
     */
    public static FilterNode optionalNode(JsonNode parent, String key, String path, int depth, ParseContext ctx) {
        JsonNode node = parent == null ? null : parent.get(key);
        if (node == null || node.isNull()) {
            return null;
        }
        return parseNode(node, KeyPath.child(path, key), depth, ctx);
    }

    /**
     * 解析条件树并校验深度、结构和取值形态。
     */
    public static FilterNode parseNode(JsonNode node, String path, int depth, ParseContext ctx) {
        QuerySpecValidator.checkConditionDepth(path, depth);
        if (node == null || !node.isObject()) {
            throw DslErrors.conditionObjectRequired(path, node);
        }

        String type = requireTextField(node, QueryKeys.TYPE, path, ctx).toLowerCase(Locale.ROOT);
        FilterNode.Kind kind = KINDS.get(type);
        if (kind == null) {
            throw DslErrors.invalidConditionType(path, type);
        }
        switch (kind) {
            case AND:
                return FilterNode.and(parseGroupItems(node, path, depth, ctx));
            case OR:
                return FilterNode.or(parseGroupItems(node, path, depth, ctx));
            case NOT:
                return parseNot(node, path, depth, ctx);
            case EXISTS:
                return parseExists(node, path, depth, ctx);
            case COMPARE:
                return parseCompare(node, path, ctx);
            default:
                throw DslErrors.invalidConditionType(path, type);
        }
    }

    private static List<FilterNode> parseGroupItems(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, QueryKeys.GROUP_KEYS, path, ctx);
        JsonNode items = node.get(QueryKeys.ITEMS);
        if (items == null || items.isNull() || !items.isArray() || items.size() == 0) {
            throw DslErrors.conditionItemsRequired(path);
        }

        String itemsPath = KeyPath.child(path, QueryKeys.ITEMS);
        List<FilterNode> children = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            children.add(parseNode(items.get(i), KeyPath.index(itemsPath, i), depth + 1, ctx));
        }
        return children;
    }

    private static FilterNode parseNot(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, QueryKeys.NOT_KEYS, path, ctx);
        JsonNode item = node.get(QueryKeys.ITEM);
        if (item == null || item.isNull() || !item.isObject()) {
            throw DslErrors.notItemRequired(path);
        }
        return FilterNode.not(parseNode(item, KeyPath.child(path, QueryKeys.ITEM), depth + 1, ctx));
    }

    private static FilterNode parseExists(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, QueryKeys.EXISTS_KEYS, path, ctx);
        String relation = requireTextField(node, QueryKeys.RELATION, path, ctx);
        FilterNode inner = optionalNode(node, QueryKeys.WHERE, path, depth + 1, ctx);
        return FilterNode.exists(relation, inner);
    }

    private static FilterNode parseCompare(JsonNode node, String path, ParseContext ctx) {
        rejectUnknownKeys(node, QueryKeys.COMPARE_KEYS, path, ctx);
        String field = requireTextField(node, QueryKeys.FIELD, path, ctx);
        FilterOperator op = ctx.operators().resolve(requireTextField(node, QueryKeys.OP, path, ctx));

        if (op.isList()) {
            List<Object> values = parseValues(node, op, path, ctx);
            return FilterNode.compareList(field, op, values);
        }

        Object value = parseValue(node, op, path, ctx);
        return FilterNode.compare(field, op, value);
    }

    private static List<Object> parseValues(JsonNode node, FilterOperator op, String path, ParseContext ctx) {
        if (node.hasNonNull(QueryKeys.VALUE)) {
            throw DslErrors.operatorRequiresValues(path, op.symbol());
        }

        JsonNode valuesNode = node.get(QueryKeys.VALUES);
        if (valuesNode == null || !valuesNode.isArray()) {
            throw DslErrors.operatorValuesMustBeArray(path, op.symbol());
        }
        QuerySpecValidator.checkValueCount(path, op, valuesNode.size());

        String valuesPath = KeyPath.child(path, QueryKeys.VALUES);
        List<Object> values = new ArrayList<>();
        for (int i = 0; i < valuesNode.size(); i++) {
            values.add(ctx.scalarCoercion().coerce(valuesNode.get(i), KeyPath.index(valuesPath, i)));
        }
        return values;
    }

    private static Object parseValue(JsonNode node, FilterOperator op, String path, ParseContext ctx) {
        if (node.hasNonNull(QueryKeys.VALUES)) {
            throw DslErrors.unexpectedOperatorValues(path, op.symbol(), op.needsValue());
        }

        if (!op.needsValue()) {
            if (node.has(QueryKeys.VALUE)) {
                throw DslErrors.unexpectedOperatorValue(path, op.symbol());
            }
            return null;
        }

        JsonNode value = node.get(QueryKeys.VALUE);
        if (value == null || value.isNull()) {
            throw DslErrors.operatorRequiresValue(path, op.symbol());
        }
        return ctx.scalarCoercion().coerce(value, KeyPath.child(path, QueryKeys.VALUE));
    }

    /**
     * 通过 {@link org.jsonquerydsl.parse.spi.UnknownKeyHandler} 处理未知键，默认抛出异常。
     */
    public static void rejectUnknownKeys(JsonNode node, Set<String> allowed, String path, ParseContext ctx) {
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowed.contains(name)) {
                ctx.unknownKeyHandler().onUnknownKey(path, name, allowed);
            }
        }
    }

    /**
     * 读取必填字符串并去除首尾空白。字段缺失、值为 {@code null}、类型不符或去除空白后为空时抛出异常。
     */
    public static String requireTextField(JsonNode node, String key, String path, ParseContext ctx) {
        JsonNode value = node.get(key);
        if (value == null || value.isNull()) {
            throw DslErrors.missingField(path, key);
        }
        if (!value.isTextual()) {
            throw DslErrors.fieldMustBeString(path, key, value);
        }

        String text = value.textValue().trim();
        if (text.isEmpty()) {
            throw DslErrors.blankField(path, key);
        }
        return text;
    }
}
