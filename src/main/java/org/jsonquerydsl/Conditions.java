package org.jsonquerydsl;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.internal.BuiltinOperator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.jsonquerydsl.internal.QueryKeys.trimReference;

/**
 * 构造可用于行过滤和分组过滤的条件。保留 Java 参数类型，按传入顺序复制数组和集合。
 */
public final class Conditions {

    private Conditions() {
    }

    /**
     * 等于指定值。判断空值请用 {@link #isNull(String)}。
     */
    public static FilterNode eq(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.EQ.operator(), value);
    }

    /**
     * 不等于指定值。判断非空请用 {@link #isNotNull(String)}。
     */
    public static FilterNode neq(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.NEQ.operator(), value);
    }

    /**
     * 大于指定值。
     */
    public static FilterNode gt(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.GT.operator(), value);
    }

    /**
     * 大于或等于指定值。
     */
    public static FilterNode gte(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.GTE.operator(), value);
    }

    /**
     * 小于指定值。
     */
    public static FilterNode lt(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.LT.operator(), value);
    }

    /**
     * 小于或等于指定值。
     */
    public static FilterNode lte(String field, Object value) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.LTE.operator(), value);
    }

    /**
     * 按 SQL LIKE 模式匹配，通配符由调用方提供。
     */
    public static FilterNode like(String field, String pattern) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.LIKE.operator(), pattern);
    }

    /**
     * 匹配任一指定值，至少提供一个值。
     */
    public static FilterNode in(String field, Object... values) {
        return FilterNode.compareList(trimReference(field), BuiltinOperator.IN.operator(), copy(values));
    }

    /**
     * 匹配非空集合中的任一值。
     */
    public static FilterNode in(String field, Collection<?> values) {
        return FilterNode.compareList(trimReference(field), BuiltinOperator.IN.operator(), copy(values));
    }

    /**
     * 排除指定值，至少提供一个值。
     */
    public static FilterNode notIn(String field, Object... values) {
        return FilterNode.compareList(trimReference(field), BuiltinOperator.NOT_IN.operator(), copy(values));
    }

    /**
     * 排除非空集合中的所有值。
     */
    public static FilterNode notIn(String field, Collection<?> values) {
        return FilterNode.compareList(trimReference(field), BuiltinOperator.NOT_IN.operator(), copy(values));
    }

    /**
     * 匹配包含上下界的闭区间。
     */
    public static FilterNode between(String field, Object lower, Object upper) {
        return FilterNode.compareList(trimReference(field), BuiltinOperator.BETWEEN.operator(), Arrays.asList(lower, upper));
    }

    /**
     * 判断字段为空。
     */
    public static FilterNode isNull(String field) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.IS_NULL.operator(), null);
    }

    /**
     * 判断字段非空。
     */
    public static FilterNode isNotNull(String field) {
        return FilterNode.compare(trimReference(field), BuiltinOperator.IS_NOT_NULL.operator(), null);
    }

    /**
     * 要求所有子条件成立，至少提供一个条件。
     */
    public static FilterNode and(FilterNode... items) {
        return FilterNode.and(copy(items));
    }

    /**
     * 要求至少一个子条件成立，至少提供一个条件。
     */
    public static FilterNode or(FilterNode... items) {
        return FilterNode.or(copy(items));
    }

    /**
     * 对单个条件取反。
     */
    public static FilterNode not(FilterNode item) {
        return FilterNode.not(item);
    }

    /**
     * 筛选存在关联记录的行，仅用于行过滤。
     */
    public static FilterNode exists(String relation) {
        return exists(relation, null);
    }

    /**
     * 筛选存在符合内部条件的关联记录的行，内部字段相对于目标表解析。
     */
    public static FilterNode exists(String relation, FilterNode inner) {
        return FilterNode.exists(trimReference(relation), inner);
    }

    private static <T> List<T> copy(T[] items) {
        return items == null ? Collections.emptyList() : new ArrayList<>(Arrays.asList(items));
    }

    private static List<Object> copy(Collection<?> values) {
        return values == null ? Collections.emptyList() : new ArrayList<>(values);
    }
}
