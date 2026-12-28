package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 按表名和关系标识查询内存中的元数据。
 */
public final class InMemoryQuerySchema implements QuerySchema {

    private final Map<String, TableSchema> tables;
    private final Map<String, RelationSchema> relations;

    /**
     * 重复的表名或关系标识使用最后一个定义。
     */
    public InMemoryQuerySchema(
            Collection<? extends TableSchema> tables,
            Collection<? extends RelationSchema> relations
    ) {
        Map<String, TableSchema> tablesByName = new LinkedHashMap<>();
        for (TableSchema table : tables) {
            tablesByName.put(table.name(), table);
        }

        Map<String, RelationSchema> relationsById = new LinkedHashMap<>();
        for (RelationSchema relation : relations) {
            relationsById.put(relation.id(), relation);
        }

        this.tables = Collections.unmodifiableMap(tablesByName);
        this.relations = Collections.unmodifiableMap(relationsById);
    }

    @Override
    public TableSchema table(String name) {
        return tables.get(name);
    }

    @Override
    public RelationSchema relation(String id) {
        return relations.get(id);
    }
}
