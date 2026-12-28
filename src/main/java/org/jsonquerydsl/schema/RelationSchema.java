package org.jsonquerydsl.schema;

/**
 * 表关系的连接列、基数和默认连接类型。
 */
public interface RelationSchema {

    /**
     * {@code joins} 和 {@code exists} 使用的关系标识。
     */
    String id();

    /**
     * 起始表名。
     */
    String fromTable();

    /**
     * 目标表名。
     */
    String toTable();

    /**
     * 起始侧连接列。
     */
    String fromColumn();

    /**
     * 目标侧连接列。
     */
    String toColumn();

    /**
     * 关系基数。
     */
    Cardinality cardinality();

    /**
     * 连接项省略类型时使用的默认值。
     */
    JoinType defaultJoin();
}
