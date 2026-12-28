package org.jsonquerydsl.ast;

/**
 * 查询结果列。字段投影记录字段引用、来源表和来源字段标识。
 */
public final class ResultColumn {

    private final String name;
    private final String field;
    private final boolean metric;
    private final FieldType type;
    private final String sourceTable;
    private final String sourceField;

    public ResultColumn(String name, String field, boolean metric, FieldType type) {
        this(name, field, metric, type, null, null);
    }

    public ResultColumn(String name, String field, boolean metric, FieldType type,
                        String sourceTable, String sourceField) {
        this.name = name;
        this.field = field;
        this.metric = metric;
        this.type = type;
        this.sourceTable = sourceTable;
        this.sourceField = sourceField;
    }

    public String name() {
        return name;
    }

    public String field() {
        return field;
    }

    public boolean metric() {
        return metric;
    }

    public FieldType type() {
        return type;
    }

    /**
     * 返回字段投影的物理表名。未指定来源时返回 {@code null}。
     */
    public String sourceTable() {
        return sourceTable;
    }

    /**
     * 返回字段投影的来源字段标识。未指定来源时返回 {@code null}。
     */
    public String sourceField() {
        return sourceField;
    }
}
