package org.jsonquerydsl.ast;

import org.jsonquerydsl.error.DslErrors;

/**
 * 显式选择、指标、分组和排序列表的不可变长度上限。零表示相应列表必须为空。
 */
public final class QueryLimits {

    private static final String SELECT_LIMIT = "maxSelectFields";
    private static final String METRIC_LIMIT = "maxMetrics";
    private static final String GROUP_LIMIT = "maxGroupBy";
    private static final String ORDER_LIMIT = "maxOrderBy";
    private static final QueryLimits DEFAULTS = new QueryLimits(
            QuerySpec.MAX_SELECT_FIELDS, QuerySpec.MAX_METRICS, QuerySpec.MAX_GROUP_BY, QuerySpec.MAX_ORDER_BY
    );

    private final int maxSelectFields;
    private final int maxMetrics;
    private final int maxGroupBy;
    private final int maxOrderBy;

    private QueryLimits(int maxSelectFields, int maxMetrics, int maxGroupBy, int maxOrderBy) {
        this.maxSelectFields = nonNegative(SELECT_LIMIT, maxSelectFields);
        this.maxMetrics = nonNegative(METRIC_LIMIT, maxMetrics);
        this.maxGroupBy = nonNegative(GROUP_LIMIT, maxGroupBy);
        this.maxOrderBy = nonNegative(ORDER_LIMIT, maxOrderBy);
    }

    /**
     * 返回默认配置。
     */
    public static QueryLimits defaults() {
        return DEFAULTS;
    }

    /**
     * 返回使用指定显式选择字段数上限的配置。
     */
    public QueryLimits withMaxSelectFields(int limit) {
        return new QueryLimits(limit, maxMetrics, maxGroupBy, maxOrderBy);
    }

    /**
     * 返回使用指定指标数上限的配置。
     */
    public QueryLimits withMaxMetrics(int limit) {
        return new QueryLimits(maxSelectFields, limit, maxGroupBy, maxOrderBy);
    }

    /**
     * 返回使用指定分组维度数上限的配置。
     */
    public QueryLimits withMaxGroupBy(int limit) {
        return new QueryLimits(maxSelectFields, maxMetrics, limit, maxOrderBy);
    }

    /**
     * 返回使用指定排序项数上限的配置。
     */
    public QueryLimits withMaxOrderBy(int limit) {
        return new QueryLimits(maxSelectFields, maxMetrics, maxGroupBy, limit);
    }

    /**
     * 返回显式选择字段数上限。
     */
    public int maxSelectFields() {
        return maxSelectFields;
    }

    /**
     * 返回指标数上限。
     */
    public int maxMetrics() {
        return maxMetrics;
    }

    /**
     * 返回分组维度数上限。
     */
    public int maxGroupBy() {
        return maxGroupBy;
    }

    /**
     * 返回排序项数上限。
     */
    public int maxOrderBy() {
        return maxOrderBy;
    }

    private static int nonNegative(String name, int limit) {
        if (limit < 0) {
            throw DslErrors.negativeQueryLimit(name, limit);
        }
        return limit;
    }
}
