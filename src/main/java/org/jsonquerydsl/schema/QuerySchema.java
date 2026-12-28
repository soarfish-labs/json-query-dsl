package org.jsonquerydsl.schema;

/**
 * 提供查询可用的表和关系元数据。
 */
public interface QuerySchema {

    /**
     * 按名称查找表。未找到时返回 {@code null}。表名是否区分大小写由实现决定。
     */
    TableSchema table(String name);

    /**
     * 按标识查找关系。未找到时返回 {@code null}。
     */
    RelationSchema relation(String id);
}
