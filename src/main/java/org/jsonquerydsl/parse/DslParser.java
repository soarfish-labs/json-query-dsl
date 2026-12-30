package org.jsonquerydsl.parse;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QueryLimits;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.ast.QuerySpecValidator;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.KeyPath;
import org.jsonquerydsl.internal.QueryKeys;
import org.jsonquerydsl.parse.spi.ParseInterceptor;
import org.jsonquerydsl.schema.JoinType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 解析查询 JSON 并执行解析拦截器。
 */
public final class DslParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static {
        MAPPER.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
        MAPPER.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        MAPPER.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    private final ParseContext ctx;
    private final QueryLimits limits;

    public DslParser(ParseContext ctx) {
        this(ctx, QueryLimits.defaults());
    }

    /**
     * 配置解析完成后使用的查询列表上限。
     */
    public DslParser(ParseContext ctx, QueryLimits limits) {
        this.ctx = ctx;
        this.limits = Objects.requireNonNull(limits, DslMessages.QUERY_LIMITS_REQUIRED);
    }

    /**
     * 解析以 {@link Map} 表示的查询。
     */
    public QuerySpec parse(Map<String, Object> query) {
        DslAssert.notNull(query, DslMessages.DSL_REQUIRED);

        String json;
        try {
            json = MAPPER.writeValueAsString(query);
        } catch (Exception ex) {
            throw DslErrors.querySerializationFailed(ex);
        }

        return parse(json);
    }

    /**
     * 解析 DSL 文本。解析前按顺序调用 {@code beforeParse}，成功后按相反顺序调用 {@code afterParse}。
     */
    public QuerySpec parse(String dsl) {
        String text = trimToNull(dsl);
        DslAssert.notNull(text, DslMessages.DSL_REQUIRED);

        for (ParseInterceptor interceptor : ctx.interceptors()) {
            text = interceptor.beforeParse(text);
        }

        QuerySpec spec = doParse(text);

        for (int i = ctx.interceptors().size() - 1; i >= 0; i--) {
            ctx.interceptors().get(i).afterParse(spec);
        }
        QuerySpecValidator.validateListLimits(spec, limits);
        return spec;
    }

    private QuerySpec doParse(String text) {
        JsonNode root = readQueryObject(text);
        QuerySpec spec = new QuerySpec();
        spec.setTable(FilterNodeParser.requireTextField(root, QueryKeys.TABLE, QueryKeys.QUERY_PATH, ctx));
        if (root.has(QueryKeys.COUNT_MODE)) {
            String countMode = FilterNodeParser.requireTextField(root, QueryKeys.COUNT_MODE, QueryKeys.QUERY_PATH, ctx);
            spec.setCountMode(countMode.toUpperCase(Locale.ROOT));
        }

        spec.setSelect(textList(root, QueryKeys.SELECT));
        spec.setJoins(parseJoins(root.get(QueryKeys.JOINS)));
        spec.setGroupBy(textList(root, QueryKeys.GROUP_BY));
        spec.setMetrics(textList(root, QueryKeys.METRICS));
        QuerySpecValidator.validateProjection(spec);

        spec.setWhere(FilterNodeParser.optionalNode(root, QueryKeys.WHERE, QueryKeys.QUERY_PATH, 1, ctx));
        spec.setHaving(FilterNodeParser.optionalNode(root, QueryKeys.HAVING, QueryKeys.QUERY_PATH, 1, ctx));

        spec.setOrderBy(parseOrderBy(root.get(QueryKeys.ORDER_BY)));
        spec.setPageNum(positiveInt(root, QueryKeys.PAGE_NUM));
        spec.setPageSize(positiveInt(root, QueryKeys.PAGE_SIZE));
        return spec;
    }

    private JsonNode readQueryObject(String text) {
        if (text.length() > QuerySpec.MAX_DSL_LENGTH) {
            throw DslErrors.queryTooLong(QuerySpec.MAX_DSL_LENGTH, text.length());
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(text);
        } catch (Exception e) {
            throw DslErrors.invalidJson(e);
        }

        if (root == null || !root.isObject()) {
            throw DslErrors.queryObjectRequired(root);
        }
        FilterNodeParser.rejectUnknownKeys(root, QueryKeys.ROOT_KEYS, QueryKeys.QUERY_PATH, ctx);
        return root;
    }

    private List<JoinSpec> parseJoins(JsonNode node) {
        List<JoinSpec> joins = new ArrayList<>();
        if (node == null) {
            return joins;
        }
        if (!node.isArray()) {
            throw DslErrors.invalidJoins(QuerySpec.MAX_JOINS);
        }
        QuerySpecValidator.checkJoinCount(node.size());

        for (JsonNode item : node) {
            DslAssert.isTrue(item.isObject(), DslMessages.JOIN_OBJECT_REQUIRED);
            FilterNodeParser.rejectUnknownKeys(item, QueryKeys.JOIN_KEYS, QueryKeys.JOINS, ctx);
            String relation = FilterNodeParser.requireTextField(item, QueryKeys.RELATION, QueryKeys.JOINS, ctx);
            String alias = item.hasNonNull(QueryKeys.ALIAS)
                    ? FilterNodeParser.requireTextField(item, QueryKeys.ALIAS, QueryKeys.JOINS, ctx) : null;
            String from = item.has(QueryKeys.FROM)
                    ? FilterNodeParser.requireTextField(item, QueryKeys.FROM, QueryKeys.JOINS, ctx)
                    : QueryKeys.ROOT_REFERENCE;
            String type = item.has(QueryKeys.TYPE)
                    ? FilterNodeParser.requireTextField(item, QueryKeys.TYPE, QueryKeys.JOINS, ctx)
                    : JoinType.LEFT.name();
            joins.add(new JoinSpec(relation, alias, from, type));
        }
        return joins;
    }

    private List<OrderSpec> parseOrderBy(JsonNode node) {
        List<OrderSpec> list = new ArrayList<>();
        if (node == null || node.isNull()) {
            return list;
        }
        DslAssert.isTrue(node.isArray(), DslMessages.ORDER_BY_ARRAY_REQUIRED);

        for (int i = 0; i < node.size(); i++) {
            JsonNode item = node.get(i);
            String path = KeyPath.index(QueryKeys.ORDER_BY_PATH, i);
            if (item == null || item.isNull()) {
                throw DslErrors.nullOrderItem(path);
            }
            if (item.isTextual()) {
                list.add(parseOrderText(item.textValue(), path));
                continue;
            }
            if (!item.isObject()) {
                throw DslErrors.invalidOrderItem(path, item);
            }

            FilterNodeParser.rejectUnknownKeys(item, QueryKeys.ORDER_KEYS, path, ctx);
            String field = FilterNodeParser.requireTextField(item, QueryKeys.FIELD, path, ctx);
            list.add(new OrderSpec(field, isDesc(requireDirection(item, path), path)));
        }
        return list;
    }

    private OrderSpec parseOrderText(String raw, String path) {
        String text = trimToEmpty(raw);
        if (text.isEmpty()) {
            throw DslErrors.blankOrderText(path);
        }
        String[] parts = text.split("\\s+");
        if (parts.length > 2) {
            throw DslErrors.invalidOrderText(path, raw);
        }
        return new OrderSpec(parts[0], parts.length == 2 && isDesc(parts[1], path));
    }

    private String requireDirection(JsonNode item, String path) {
        JsonNode node = item.get(QueryKeys.DIRECTION);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw DslErrors.orderDirectionMustBeString(path, node);
        }
        String value = node.textValue().trim();
        if (value.isEmpty()) {
            throw DslErrors.blankOrderDirection(path);
        }
        return value;
    }

    private boolean isDesc(String direction, String path) {
        String value = trimToNull(direction);
        if (value == null) {
            return false;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if (!QueryKeys.ASC.equals(upper) && !QueryKeys.DESC.equals(upper)) {
            throw DslErrors.invalidOrderDirection(path, direction);
        }
        return QueryKeys.DESC.equals(upper);
    }

    private List<String> textList(JsonNode parent, String key) {
        List<String> list = new ArrayList<>();
        JsonNode node = parent.get(key);
        if (node == null || node.isNull()) {
            return list;
        }
        if (!node.isArray()) {
            throw DslErrors.stringArrayRequired(key, node);
        }

        for (int i = 0; i < node.size(); i++) {
            JsonNode item = node.get(i);
            if (item == null || item.isNull() || !item.isTextual()) {
                throw DslErrors.nonStringArrayItem(key, i);
            }
            String value = item.textValue().trim();
            if (value.isEmpty()) {
                throw DslErrors.blankArrayItem(key, i);
            }
            list.add(value);
        }
        return list;
    }

    private Integer positiveInt(JsonNode parent, String key) {
        JsonNode node = parent.get(key);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw DslErrors.integerRequired(key, node);
        }

        int value = node.intValue();
        if (value < 1) {
            throw DslErrors.positiveIntegerRequired(key, value);
        }
        return value;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
