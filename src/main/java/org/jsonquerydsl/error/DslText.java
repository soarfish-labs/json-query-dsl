package org.jsonquerydsl.error;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeType;

import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;

/**
 * 格式化 DSL 文案。
 */
public final class DslText {

    private DslText() {
    }

    /**
     * 使用 {@link Locale#ROOT} 格式化文案模板。
     */
    public static String format(String template, Object... arguments) {
        return String.format(Locale.ROOT, template, arguments);
    }

    /**
     * 按迭代顺序用 {@code /} 拼接键名，跳过开头的空字符串。
     */
    public static String joinKeys(Set<String> names) {
        StringJoiner keys = new StringJoiner("/");
        for (String name : names) {
            if (keys.length() > 0 || !"".equals(name)) {
                keys.add(name);
            }
        }
        return keys.toString();
    }

    /**
     * 返回 JSON 节点类型在错误文案中的名称。
     */
    public static String nodeKind(JsonNode node) {
        if (node == null) {
            return DslMessages.NODE_KIND_MISSING;
        }
        if (node.isObject()) {
            return DslMessages.NODE_KIND_OBJECT;
        }
        if (node.isArray()) {
            return DslMessages.NODE_KIND_ARRAY;
        }

        JsonNodeType type = node.getNodeType();
        switch (type) {
            case STRING:
                return DslMessages.NODE_KIND_STRING;
            case NUMBER:
                return DslMessages.NODE_KIND_NUMBER;
            case BOOLEAN:
                return DslMessages.NODE_KIND_BOOLEAN;
            case NULL:
                return DslMessages.NODE_KIND_NULL;
            default:
                return type.name();
        }
    }
}
