package org.jsonquerydsl.schema.memory;

import org.jsonquerydsl.schema.FieldSchema;
import org.jsonquerydsl.schema.TableSchema;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按标识查询表字段，并按声明顺序提供字段集合。
 */
public final class InMemoryTableSchema implements TableSchema {

    private final String name;
    private final String alias;
    private final List<FieldSchema> fields;
    private final Map<String, FieldSchema> fieldsById;

    /**
     * 保存字段列表的副本。查找重复标识时返回最后一个定义。
     */
    public InMemoryTableSchema(String name, String alias, List<? extends FieldSchema> fields) {
        this.name = name;
        this.alias = alias;
        this.fields = Collections.unmodifiableList(new ArrayList<>(fields));

        Map<String, FieldSchema> byId = new LinkedHashMap<>();
        for (FieldSchema field : this.fields) {
            byId.put(field.id(), field);
        }
        this.fieldsById = Collections.unmodifiableMap(byId);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String alias() {
        return alias;
    }

    @Override
    public FieldSchema field(String id) {
        return fieldsById.get(id);
    }

    @Override
    public Collection<FieldSchema> fields() {
        return fields;
    }
}
