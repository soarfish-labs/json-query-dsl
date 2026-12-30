package org.jsonquerydsl.ast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 过滤条件树节点。
 */
public final class FilterNode {

    /**
     * 条件节点形态。
     */
    public enum Kind {
        AND,
        OR,
        NOT,
        EXISTS,
        COMPARE
    }

    private final Kind kind;
    private final List<FilterNode> children;
    private final FilterOperator operator;
    private final String field;
    private final Object value;
    private final List<Object> values;
    private final String relation;

    private FilterNode(Kind kind, List<FilterNode> children, FilterOperator operator,
                       String field, Object value, List<Object> values, String relation) {
        this.kind = kind;
        this.children = children == null ? Collections.<FilterNode>emptyList() : children;
        this.operator = operator;
        this.field = field;
        this.value = value;
        this.values = values;
        this.relation = relation;
    }

    /**
     * 构造 {@code AND} 条件。
     */
    public static FilterNode and(List<FilterNode> items) {
        return new FilterNode(Kind.AND, items, null, null, null, null, null);
    }

    /**
     * 构造 {@code OR} 条件。
     */
    public static FilterNode or(List<FilterNode> items) {
        return new FilterNode(Kind.OR, items, null, null, null, null, null);
    }

    /**
     * 构造 {@code NOT} 条件。
     */
    public static FilterNode not(FilterNode item) {
        return new FilterNode(Kind.NOT, new ArrayList<>(Arrays.asList(item)), null, null, null, null, null);
    }

    /**
     * 构造关联子查询的 {@code EXISTS} 条件。
     */
    public static FilterNode exists(String relation, FilterNode inner) {
        List<FilterNode> children = inner == null
                ? Collections.<FilterNode>emptyList()
                : new ArrayList<>(Arrays.asList(inner));
        return new FilterNode(Kind.EXISTS, children, null, null, null, null, relation);
    }

    /**
     * 构造单值或无取值的比较条件。
     */
    public static FilterNode compare(String field, FilterOperator operator, Object value) {
        return new FilterNode(Kind.COMPARE, null, operator, field, value, null, null);
    }

    /**
     * 构造使用值列表的比较条件。
     */
    public static FilterNode compareList(String field, FilterOperator operator, List<Object> values) {
        return new FilterNode(Kind.COMPARE, null, operator, field, null, values, null);
    }

    public Kind kind() {
        return kind;
    }

    public List<FilterNode> children() {
        return children;
    }

    public FilterOperator operator() {
        return operator;
    }

    public String field() {
        return field;
    }

    public Object value() {
        return value;
    }

    public List<Object> values() {
        return values == null ? Collections.emptyList() : values;
    }

    /**
     * 返回是否显式传入值列表，包括空列表。
     */
    boolean hasValueList() {
        return values != null;
    }

    public String relation() {
        return relation;
    }

    /**
     * 复制条件树和取值列表，保留每个绑定值的 Java 类型和对象引用。
     */
    FilterNode copy() {
        if (kind == Kind.COMPARE) {
            return values == null ? this : compareList(field, operator, new ArrayList<>(values));
        }
        List<FilterNode> copies = new ArrayList<>(children.size());
        for (FilterNode child : children) {
            copies.add(child.copy());
        }
        return new FilterNode(kind, copies, operator, field, value, null, relation);
    }

    /**
     * 优先返回非空值列表。仅提供标量时返回单元素列表。缺少取值时返回空列表。
     */
    public List<Object> effectiveValues() {
        if (hasValueList() && !values.isEmpty()) {
            return values;
        }
        return value == null ? Collections.emptyList() : Collections.singletonList(value);
    }
}
