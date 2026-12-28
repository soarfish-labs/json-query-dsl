package org.jsonquerydsl.parse;

import com.fasterxml.jackson.databind.JsonNode;
import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.FilterOperator;
import org.jsonquerydsl.ast.QuerySpecValidator;
import org.jsonquerydsl.error.DslErrors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 将 {@link JsonNode} 解析为 {@link FilterNode}。
 */
public final class FilterNodeParser {

    private static final String TYPE = "type";
    private static final String ITEMS = "items";
    private static final String ITEM = "item";
    private static final String FIELD = "field";
    private static final String OP = "op";
    private static final String VALUE = "value";
    private static final String VALUES = "values";
    private static final String RELATION = "relation";
    private static final String WHERE = "where";

    private static final Set<String> GROUP_KEYS = keys(TYPE, ITEMS);
    private static final Set<String> NOT_KEYS = keys(TYPE, ITEM);
    private static final Set<String> COMPARE_KEYS = keys(TYPE, FIELD, OP, VALUE, VALUES);
    private static final Set<String> EXISTS_KEYS = keys(TYPE, RELATION, WHERE);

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
        return parseNode(node, path + "." + key, depth, ctx);
    }

    /**
     * 解析条件树并校验深度、结构和取值形态。
     */
    public static FilterNode parseNode(JsonNode node, String path, int depth, ParseContext ctx) {
        QuerySpecValidator.checkConditionDepth(path, depth);
        if (node == null || !node.isObject()) {
            throw DslErrors.conditionObjectRequired(path, node);
        }

        String type = requireTextField(node, TYPE, path, ctx).toLowerCase(Locale.ROOT);
        switch (type) {
            case "and":
                return FilterNode.and(parseGroupItems(node, path, depth, ctx));
            case "or":
                return FilterNode.or(parseGroupItems(node, path, depth, ctx));
            case "not":
                return parseNot(node, path, depth, ctx);
            case "exists":
                return parseExists(node, path, depth, ctx);
            case "compare":
                return parseCompare(node, path, ctx);
            default:
                throw DslErrors.invalidConditionType(path, type);
        }
    }

    private static List<FilterNode> parseGroupItems(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, GROUP_KEYS, path, ctx);
        JsonNode items = node.get(ITEMS);
        if (items == null || items.isNull() || !items.isArray() || items.size() == 0) {
            throw DslErrors.conditionItemsRequired(path);
        }

        List<FilterNode> children = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            children.add(parseNode(items.get(i), path + ("." + ITEMS + "[") + i + "]", depth + 1, ctx));
        }
        return children;
    }

    private static FilterNode parseNot(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, NOT_KEYS, path, ctx);
        JsonNode item = node.get(ITEM);
        if (item == null || item.isNull() || !item.isObject()) {
            throw DslErrors.notItemRequired(path);
        }
        return FilterNode.not(parseNode(item, path + ("." + ITEM), depth + 1, ctx));
    }

    private static FilterNode parseExists(JsonNode node, String path, int depth, ParseContext ctx) {
        rejectUnknownKeys(node, EXISTS_KEYS, path, ctx);
        String relation = requireTextField(node, RELATION, path, ctx);
        FilterNode inner = optionalNode(node, WHERE, path, depth + 1, ctx);
        return FilterNode.exists(relation, inner);
    }

    private static FilterNode parseCompare(JsonNode node, String path, ParseContext ctx) {
        rejectUnknownKeys(node, COMPARE_KEYS, path, ctx);
        String field = requireTextField(node, FIELD, path, ctx);
        FilterOperator op = ctx.operators().resolve(requireTextField(node, OP, path, ctx));

        if (op.isList()) {
            List<Object> values = parseValues(node, op, path, ctx);
            return FilterNode.compareList(field, op, values);
        }

        Object value = parseValue(node, op, path, ctx);
        return FilterNode.compare(field, op, value);
    }

    private static List<Object> parseValues(JsonNode node, FilterOperator op, String path, ParseContext ctx) {
        if (node.hasNonNull(VALUE)) {
            throw DslErrors.operatorRequiresValues(path, op.symbol());
        }

        JsonNode valuesNode = node.get(VALUES);
        if (valuesNode == null || !valuesNode.isArray()) {
            throw DslErrors.operatorValuesMustBeArray(path, op.symbol());
        }
        QuerySpecValidator.checkValueCount(path, op, valuesNode.size());

        String valuesPath = path + "." + VALUES;
        List<Object> values = new ArrayList<>();
        for (int i = 0; i < valuesNode.size(); i++) {
            values.add(ctx.scalarCoercion().coerce(valuesNode.get(i), valuesPath + "[" + i + "]"));
        }
        return values;
    }

    private static Object parseValue(JsonNode node, FilterOperator op, String path, ParseContext ctx) {
        if (node.hasNonNull(VALUES)) {
            throw DslErrors.unexpectedOperatorValues(path, op.symbol(), op.needsValue());
        }

        if (!op.needsValue()) {
            if (node.has(VALUE)) {
                throw DslErrors.unexpectedOperatorValue(path, op.symbol());
            }
            return null;
        }

        JsonNode value = node.get(VALUE);
        if (value == null || value.isNull()) {
            throw DslErrors.operatorRequiresValue(path, op.symbol());
        }
        return ctx.scalarCoercion().coerce(value, path + "." + VALUE);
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

    /**
     * 按声明顺序构造只读键集。
     */
    static Set<String> keys(String... names) {
        Set<String> set = new LinkedHashSet<>();
        for (String name : names) {
            set.add(name);
        }
        return Collections.unmodifiableSet(set);
    }
}
