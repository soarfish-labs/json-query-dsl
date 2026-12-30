package org.jsonquerydsl.schema;

import java.util.Collections;
import java.util.List;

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
     * 首个列对的起始列。完整关联条件见 {@link #on()}。
     */
    String fromColumn();

    /**
     * 首个列对的目标列。完整关联条件见 {@link #on()}。
     */
    String toColumn();

    /**
     * 按声明顺序以 AND 连接的条件，至少包含一个列对。默认适配已有的单列实现。
     */
    default List<RelationCondition> on() {
        return Collections.singletonList(RelationCondition.columns(fromColumn(), toColumn()));
    }

    /**
     * 关系基数。
     */
    Cardinality cardinality();

    /**
     * 连接项省略类型时使用的默认值。
     */
    JoinType defaultJoin();
}
