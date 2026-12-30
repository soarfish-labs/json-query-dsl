package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.BuiltinOperator;
import org.jsonquerydsl.internal.KeyPath;
import org.jsonquerydsl.internal.RelationConditions;
import org.jsonquerydsl.internal.SchemaKeys;
import org.jsonquerydsl.schema.Cardinality;
import org.jsonquerydsl.schema.FieldSchema;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.RelationCondition;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryRelationSchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 解析 YAML 中的表、字段和关系定义。
 */
final class YamlSchemaParser {

    private static final List<String> SCHEMA_KEYS = Arrays.asList(SchemaKeys.TABLES, SchemaKeys.RELATIONS);
    private static final List<String> TABLE_KEYS = Arrays.asList(SchemaKeys.NAME, SchemaKeys.ALIAS, SchemaKeys.FIELDS);
    private static final List<String> FIELD_KEYS = Arrays.asList(
            SchemaKeys.ID, SchemaKeys.COLUMN, SchemaKeys.TYPE, SchemaKeys.QUERYABLE, SchemaKeys.RETURNABLE
    );
    private static final List<String> RELATION_KEYS = Arrays.asList(
            SchemaKeys.ID, SchemaKeys.FROM_TABLE, SchemaKeys.TO_TABLE, SchemaKeys.FROM_COLUMN, SchemaKeys.TO_COLUMN,
            SchemaKeys.ON, SchemaKeys.CARDINALITY, SchemaKeys.DEFAULT_JOIN
    );
    private static final List<String> CONDITION_KEYS = Arrays.asList(
            SchemaKeys.FROM_COLUMN, SchemaKeys.TO_COLUMN, SchemaKeys.OP, SchemaKeys.VALUE
    );

    private YamlSchemaParser() {
    }

    static QuerySchema parse(String yaml) {
        Object root = readYaml(yaml);
        DslAssert.isTrue(root instanceof Map, DslMessages.SCHEMA_ROOT_MAP_REQUIRED);
        Map<?, ?> document = (Map<?, ?>) root;
        rejectUnknownKeys(document, SchemaKeys.ROOT, SCHEMA_KEYS);

        Map<String, TableSchema> tables = parseTables(rootList(document, SchemaKeys.TABLES));
        List<RelationSchema> relations = parseRelations(rootList(document, SchemaKeys.RELATIONS), tables.keySet());
        return new InMemoryQuerySchema(tables.values(), relations);
    }

    private static Object readYaml(String yaml) {
        try {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            SafeConstructor constructor = new SafeConstructor(options) {
                @Override
                protected void flattenMapping(MappingNode node) {
                    node.getValue().replaceAll(YamlSchemaParser::normalizeOnKey);
                    super.flattenMapping(node);
                }
            };
            return new Yaml(constructor).load(yaml);
        } catch (YAMLException ex) {
            throw DslErrors.yamlParseFailed(ex);
        }
    }

    /**
     * YAML 1.1 将 on 识别为布尔值。查重前只替换映射键，保留值及其锚点的类型。
     */
    private static NodeTuple normalizeOnKey(NodeTuple entry) {
        Node key = entry.getKeyNode();
        if (key instanceof ScalarNode && Tag.BOOL.equals(key.getTag())
                && SchemaKeys.ON.equals(((ScalarNode) key).getValue())) {
            ScalarNode text = new ScalarNode(Tag.STR, SchemaKeys.ON, key.getStartMark(), key.getEndMark(),
                    ((ScalarNode) key).getScalarStyle());
            return new NodeTuple(text, entry.getValueNode());
        }
        return entry;
    }

    private static Map<String, TableSchema> parseTables(List<?> nodes) {
        DslAssert.isTrue(!nodes.isEmpty(), DslMessages.SCHEMA_TABLES_MISSING);
        Map<String, TableSchema> tables = new LinkedHashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            String path = KeyPath.index(SchemaKeys.TABLES, i);
            TableSchema table = parseTable(nodes.get(i), i, path);
            if (tables.putIfAbsent(table.name(), table) != null) {
                throw DslErrors.duplicateSchemaDefinition(KeyPath.child(path, SchemaKeys.NAME), table.name());
            }
        }
        return tables;
    }

    private static TableSchema parseTable(Object node, int index, String path) {
        Supplier<IllegalArgumentException> missingName = () -> DslErrors.schemaTableNameRequired(index);
        Map<?, ?> table = requireMap(node, missingName);
        rejectUnknownKeys(table, path, TABLE_KEYS);
        String name = requireText(table, path, SchemaKeys.NAME, missingName);
        String alias = text(table, path, SchemaKeys.ALIAS);

        String fieldsPath = KeyPath.child(path, SchemaKeys.FIELDS);
        List<?> fieldNodes = list(table.get(SchemaKeys.FIELDS), fieldsPath);
        List<FieldSchema> fields = new ArrayList<>();
        Set<String> fieldIds = new HashSet<>();
        for (int i = 0; i < fieldNodes.size(); i++) {
            String fieldPath = KeyPath.index(fieldsPath, i);
            FieldSchema field = parseField(name, fieldNodes.get(i), i, fieldPath);
            if (!fieldIds.add(field.id())) {
                throw DslErrors.duplicateSchemaDefinition(KeyPath.child(fieldPath, SchemaKeys.ID), field.id());
            }
            fields.add(field);
        }
        return new InMemoryTableSchema(name, alias == null ? name : alias, fields);
    }

    private static FieldSchema parseField(String tableName, Object node, int index, String path) {
        Supplier<IllegalArgumentException> missingId = () -> DslErrors.schemaFieldIdRequired(tableName, index);
        Map<?, ?> field = requireMap(node, missingId);
        rejectUnknownKeys(field, path, FIELD_KEYS);
        String id = requireText(field, path, SchemaKeys.ID, missingId);
        String column = requireText(field, path, SchemaKeys.COLUMN,
                () -> DslErrors.schemaColumnRequired(tableName, id));

        String typeName = requireText(field, path, SchemaKeys.TYPE, () -> DslErrors.schemaFieldTypeRequired(id));
        FieldType type = parseEnum(FieldType.class, typeName, ex -> DslErrors.invalidSchemaFieldType(id, typeName, ex));
        boolean queryable = enabled(field, path, SchemaKeys.QUERYABLE);
        boolean returnable = enabled(field, path, SchemaKeys.RETURNABLE);
        return new InMemoryFieldSchema(id, column, type, queryable, returnable);
    }

    private static List<RelationSchema> parseRelations(List<?> nodes, Set<String> tableNames) {
        List<RelationSchema> relations = new ArrayList<>();
        Set<String> relationIds = new HashSet<>();
        for (int i = 0; i < nodes.size(); i++) {
            String path = KeyPath.index(SchemaKeys.RELATIONS, i);
            RelationSchema relation = parseRelation(nodes.get(i), i, path);
            if (!relationIds.add(relation.id())) {
                throw DslErrors.duplicateSchemaDefinition(KeyPath.child(path, SchemaKeys.ID), relation.id());
            }
            checkRelationEndpoint(tableNames, KeyPath.child(path, SchemaKeys.FROM_TABLE), relation.fromTable());
            checkRelationEndpoint(tableNames, KeyPath.child(path, SchemaKeys.TO_TABLE), relation.toTable());
            relations.add(relation);
        }
        return relations;
    }

    private static void checkRelationEndpoint(Set<String> tableNames, String path, String tableName) {
        if (!tableNames.contains(tableName)) {
            throw DslErrors.schemaTableReferenceNotFound(path, tableName);
        }
    }

    private static RelationSchema parseRelation(Object node, int index, String path) {
        Supplier<IllegalArgumentException> missingId = () -> DslErrors.schemaRelationIdRequired(index);
        Map<?, ?> relation = requireMap(node, missingId);
        rejectUnknownKeys(relation, path, RELATION_KEYS);
        String id = requireText(relation, path, SchemaKeys.ID, missingId);
        String fromTable = requireRelationField(relation, path, id, SchemaKeys.FROM_TABLE);
        String toTable = requireRelationField(relation, path, id, SchemaKeys.TO_TABLE);
        List<RelationCondition> on = parseConditions(relation, path, id);

        Cardinality cardinality = parseCardinality(id, text(relation, path, SchemaKeys.CARDINALITY));
        JoinType defaultJoin = parseJoin(id, text(relation, path, SchemaKeys.DEFAULT_JOIN));
        return new InMemoryRelationSchema(id, fromTable, toTable, on, cardinality, defaultJoin);
    }

    private static List<RelationCondition> parseConditions(Map<?, ?> relation, String path, String id) {
        if (!relation.containsKey(SchemaKeys.ON)) {
            String fromColumn = requireRelationField(relation, path, id, SchemaKeys.FROM_COLUMN);
            String toColumn = requireRelationField(relation, path, id, SchemaKeys.TO_COLUMN);
            return Collections.singletonList(RelationCondition.columns(fromColumn, toColumn));
        }

        String onPath = KeyPath.child(path, SchemaKeys.ON);
        if (relation.containsKey(SchemaKeys.FROM_COLUMN) || relation.containsKey(SchemaKeys.TO_COLUMN)) {
            throw DslErrors.mixedRelationConditions(onPath);
        }
        List<?> nodes = list(relation.get(SchemaKeys.ON), onPath);
        List<RelationCondition> conditions = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            conditions.add(parseCondition(nodes.get(i), KeyPath.index(onPath, i)));
        }
        RelationConditions.requireKey(path, conditions);
        return conditions;
    }

    private static RelationCondition parseCondition(Object node, String path) {
        Map<?, ?> condition = requireMap(node, () -> DslErrors.schemaMappingRequired(path));
        rejectUnknownKeys(condition, path, CONDITION_KEYS);
        if (condition.containsKey(SchemaKeys.OP)
                && !BuiltinOperator.EQ.symbol().equalsIgnoreCase(text(condition, path, SchemaKeys.OP))) {
            throw DslErrors.invalidRelationOperator(KeyPath.child(path, SchemaKeys.OP));
        }
        boolean columnPair = condition.containsKey(SchemaKeys.FROM_COLUMN);
        if (columnPair == condition.containsKey(SchemaKeys.VALUE)) {
            throw DslErrors.invalidRelationOperand(path);
        }

        String toColumn = conditionColumn(condition, path, SchemaKeys.TO_COLUMN);
        if (columnPair) {
            return RelationCondition.columns(conditionColumn(condition, path, SchemaKeys.FROM_COLUMN), toColumn);
        }
        Object value = condition.get(SchemaKeys.VALUE);
        if (!RelationConditions.isFixedValue(value)) {
            throw DslErrors.schemaScalarRequired(KeyPath.child(path, SchemaKeys.VALUE));
        }
        return RelationCondition.fixed(toColumn, value);
    }

    private static String conditionColumn(Map<?, ?> condition, String path, String key) {
        return requireText(condition, path, key, () -> DslErrors.relationColumnRequired(KeyPath.child(path, key)));
    }

    private static Cardinality parseCardinality(String relationId, String raw) {
        if (raw == null) {
            return Cardinality.ONE_TO_MANY;
        }
        return parseEnum(Cardinality.class, raw, ex -> DslErrors.invalidSchemaCardinality(relationId, raw, ex));
    }

    private static JoinType parseJoin(String relationId, String raw) {
        if (raw == null) {
            return JoinType.LEFT;
        }
        return parseEnum(JoinType.class, raw, ex -> DslErrors.invalidSchemaJoinType(relationId, raw, ex));
    }

    private static <E extends Enum<E>> E parseEnum(
            Class<E> type,
            String value,
            Function<IllegalArgumentException, IllegalArgumentException> error
    ) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw error.apply(ex);
        }
    }

    private static List<?> rootList(Map<?, ?> document, String key) {
        return list(document.get(key), key);
    }

    private static List<?> list(Object value, String path) {
        if (value == null) {
            return Collections.emptyList();
        }
        if (!(value instanceof List)) {
            throw DslErrors.schemaSequenceRequired(path);
        }
        return (List<?>) value;
    }

    private static Map<?, ?> requireMap(Object node, Supplier<IllegalArgumentException> error) {
        if (!(node instanceof Map)) {
            throw error.get();
        }
        return (Map<?, ?>) node;
    }

    private static void rejectUnknownKeys(Map<?, ?> map, String path, List<String> allowedKeys) {
        for (Object key : map.keySet()) {
            if (!allowedKeys.contains(key)) {
                throw DslErrors.schemaUnknownKey(path, key);
            }
        }
    }

    private static String text(Map<?, ?> node, String path, String key) {
        Object value = node.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String)) {
            throw DslErrors.schemaStringRequired(KeyPath.child(path, key));
        }
        String trimmed = ((String) value).trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireText(Map<?, ?> node, String path, String key, Supplier<IllegalArgumentException> error) {
        String value = text(node, path, key);
        if (value == null) {
            throw error.get();
        }
        return value;
    }

    private static String requireRelationField(Map<?, ?> relation, String path, String id, String key) {
        return requireText(relation, path, key, () -> DslErrors.schemaRelationFieldRequired(id, key));
    }

    private static boolean enabled(Map<?, ?> node, String path, String key) {
        Object value = node.get(key);
        if (value == null) {
            return true;
        }
        if (!(value instanceof Boolean)) {
            throw DslErrors.schemaBooleanRequired(KeyPath.child(path, key));
        }
        return (Boolean) value;
    }
}
