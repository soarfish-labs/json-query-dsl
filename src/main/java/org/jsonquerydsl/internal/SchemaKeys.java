package org.jsonquerydsl.internal;

/**
 * 元数据的字段名，供 YAML 解析和 Java 关系校验共用。
 */
public final class SchemaKeys {

    public static final String ROOT = "root";
    public static final String TABLES = "tables";
    public static final String RELATIONS = "relations";
    public static final String NAME = "name";
    public static final String ALIAS = "alias";
    public static final String FIELDS = "fields";
    public static final String ID = "id";
    public static final String COLUMN = "column";
    public static final String TYPE = "type";
    public static final String QUERYABLE = "queryable";
    public static final String RETURNABLE = "returnable";
    public static final String FROM_TABLE = "fromTable";
    public static final String TO_TABLE = "toTable";
    public static final String FROM_COLUMN = "fromColumn";
    public static final String TO_COLUMN = "toColumn";
    public static final String CARDINALITY = "cardinality";
    public static final String DEFAULT_JOIN = "defaultJoin";
    public static final String ON = "on";
    public static final String OP = "op";
    public static final String VALUE = "value";

    private SchemaKeys() {
    }
}
