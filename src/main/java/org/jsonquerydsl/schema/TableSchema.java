package org.jsonquerydsl.schema;

import java.util.Collection;

/**
 * 表的物理名称、别名和字段。
 */
public interface TableSchema {

    /**
     * 物理表名。
     */
    String name();

    /**
     * 主表的查询限定名和生成模式的 SQL 别名。缺省时使用物理表名。
     */
    String alias();

    /**
     * 按标识查找字段。未找到时返回 {@code null}。
     */
    FieldSchema field(String id);

    /**
     * 全部字段，顺序稳定。
     */
    Collection<FieldSchema> fields();
}
