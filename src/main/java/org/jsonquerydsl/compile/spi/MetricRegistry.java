package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.error.DslErrors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 注册指标函数，并按注册顺序使用首个支持相应指标的函数。
 */
public final class MetricRegistry {

    private final List<MetricFunction> functions;

    public MetricRegistry() {
        this(new ArrayList<>());
    }

    private MetricRegistry(List<MetricFunction> functions) {
        this.functions = functions;
    }

    /**
     * 创建含内置指标的注册表。
     */
    public static MetricRegistry withDefaults() {
        MetricRegistry registry = new MetricRegistry();
        registry.register(new RecordCountMetric());
        registry.register(new CountDistinctMetric());
        return registry;
    }

    /**
     * 按匹配顺序复制指标函数，返回独立只读快照。
     */
    public MetricRegistry snapshot() {
        return new MetricRegistry(Collections.unmodifiableList(new ArrayList<>(functions)));
    }

    /**
     * 追加一个指标函数。
     */
    public MetricRegistry register(MetricFunction function) {
        functions.add(function);
        return this;
    }

    /**
     * 渲染指标令牌为 SQL 表达式；无匹配即报错。
     */
    public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
        return resolve(metric).render(metric, columns, dialect);
    }

    /**
     * 返回第一个支持指标令牌的函数，无匹配即报错。
     */
    public MetricFunction resolve(String metric) {
        for (MetricFunction function : functions) {
            if (function.supports(metric)) {
                return function;
            }
        }
        throw DslErrors.unknownMetric(metric);
    }

    /**
     * 内置：记录总数 {@code record_count}。
     */
    static final class RecordCountMetric implements MetricFunction {
        @Override
        public boolean supports(String metric) {
            return "record_count".equals(metric);
        }

        @Override
        public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
            return "COUNT(*)";
        }
    }

    /**
     * 内置：去重计数 {@code count_distinct:<字段>}。
     */
    static final class CountDistinctMetric implements MetricFunction {
        private static final String PREFIX = "count_distinct:";

        @Override
        public boolean supports(String metric) {
            return metric != null && metric.startsWith(PREFIX) && metric.length() > PREFIX.length();
        }

        @Override
        public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
            String field = metric.substring(PREFIX.length());
            return "COUNT(DISTINCT " + columns.columnRef(field) + ")";
        }
    }
}
