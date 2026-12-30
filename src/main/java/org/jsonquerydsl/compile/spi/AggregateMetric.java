package org.jsonquerydsl.compile.spi;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.schema.FieldSchema;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * 内置聚合指标。计数不依赖字段类型，最小值和最大值保留源字段类型。
 */
enum AggregateMetric implements MetricFunction {
    RECORD_COUNT {
        @Override
        public boolean supports(String metric) {
            return "record_count".equals(metric);
        }

        @Override
        public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
            return "COUNT(*)";
        }
    },
    COUNT_DISTINCT {
        @Override
        public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
            return "COUNT(DISTINCT " + columns.columnRef(fieldId(metric)) + ")";
        }
    },
    SUM,
    AVG,
    MIN,
    MAX;

    private static final Set<FieldType> NUMERIC = EnumSet.of(FieldType.INTEGER, FieldType.DECIMAL);
    private static final Set<FieldType> ORDERABLE = EnumSet.of(
            FieldType.STRING, FieldType.INTEGER, FieldType.DECIMAL, FieldType.DATE, FieldType.TIMESTAMP
    );

    private final String prefix = name().toLowerCase(Locale.ROOT) + ":";

    @Override
    public boolean supports(String metric) {
        return metric != null && metric.startsWith(prefix) && metric.length() > prefix.length();
    }

    @Override
    public String render(String metric, ColumnResolver columns, SqlDialect dialect) {
        String field = fieldId(metric);
        FieldType type = sourceType(field, columns);
        Set<FieldType> supported = isExtremum() ? ORDERABLE : NUMERIC;
        if (!supported.contains(type)) {
            throw DslErrors.invalidMetricFieldType(metric, type, supported);
        }
        return dialect.renderAggregate(name(), columns.columnRef(field), type);
    }

    @Override
    public FieldType resultType(String metric, ColumnResolver columns) {
        return isExtremum() ? sourceType(fieldId(metric), columns) : resultType(metric);
    }

    final String fieldId(String metric) {
        return metric.substring(prefix.length());
    }

    private boolean isExtremum() {
        return this == MIN || this == MAX;
    }

    private FieldType sourceType(String field, ColumnResolver columns) {
        FieldSchema source = columns.fieldSchema(field);
        if (source == null || source.type() == null) {
            throw DslErrors.schemaFieldTypeRequired(field);
        }
        if (!source.returnable()) {
            throw DslErrors.fieldNotReturnable(field);
        }

        return source.type();
    }
}
