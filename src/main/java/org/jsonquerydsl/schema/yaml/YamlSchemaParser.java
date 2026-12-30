package org.jsonquerydsl.schema.yaml;

import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.RelationConditions;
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

    private static final List<String> SCHEMA_KEYS = Arrays.asList("tables", "relations");
    private static final List<String> TABLE_KEYS = Arrays.asList("name", "alias", "fields");
    private static final List<String> FIELD_KEYS = Arrays.asList("id", "column", "type", "queryable", "returnable");
    private static final List<String> RELATION_KEYS = Arrays.asList(
            "id", "fromTable", "toTable", "fromColumn", "toColumn", "on", "cardinality", "defaultJoin"
    );
    private static final List<String> CONDITION_KEYS = Arrays.asList("fromColumn", "toColumn", "op", "value");

    private YamlSchemaParser() {
    }

    static QuerySchema parse(String yaml) {
        Object root = readYaml(yaml);
        DslAssert.isTrue(root instanceof Map, DslMessages.SCHEMA_ROOT_MAP_REQUIRED);
        Map<?, ?> document = (Map<?, ?>) root;
        rejectUnknownKeys(document, "root", SCHEMA_KEYS);

        Map<String, TableSchema> tables = parseTables(list(document.get("tables"), "tables"));
        List<RelationSchema> relations = parseRelations(list(document.get("relations"), "relations"), tables.keySet());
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
        if (key instanceof ScalarNode && Tag.BOOL.equals(key.getTag()) && "on".equals(((ScalarNode) key).getValue())) {
            ScalarNode text = new ScalarNode(Tag.STR, "on", key.getStartMark(), key.getEndMark(),
                    ((ScalarNode) key).getScalarStyle());
            return new NodeTuple(text, entry.getValueNode());
        }
        return entry;
    }

    private static Map<String, TableSchema> parseTables(List<?> nodes) {
        DslAssert.isTrue(!nodes.isEmpty(), DslMessages.SCHEMA_TABLES_MISSING);
        Map<String, TableSchema> tables = new LinkedHashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            TableSchema table = parseTable(nodes.get(i), i);
            if (tables.putIfAbsent(table.name(), table) != null) {
                throw DslErrors.duplicateSchemaDefinition("tables[" + i + "].name", table.name());
            }
        }
        return tables;
    }

    private static TableSchema parseTable(Object node, int index) {
        String path = "tables[" + index + "]";
        Supplier<IllegalArgumentException> missingName = () -> DslErrors.schemaTableNameRequired(index);
        Map<?, ?> table = requireMap(node, missingName);
        rejectUnknownKeys(table, path, TABLE_KEYS);
        String name = requireText(table.get("name"), path + ".name", missingName);
        String alias = text(table.get("alias"), path + ".alias");

        String fieldsPath = path + ".fields";
        List<?> fieldNodes = list(table.get("fields"), fieldsPath);
        List<FieldSchema> fields = new ArrayList<>();
        Set<String> fieldIds = new HashSet<>();
        for (int i = 0; i < fieldNodes.size(); i++) {
            String fieldPath = fieldsPath + "[" + i + "]";
            FieldSchema field = parseField(name, fieldNodes.get(i), i, fieldPath);
            if (!fieldIds.add(field.id())) {
                throw DslErrors.duplicateSchemaDefinition(fieldPath + ".id", field.id());
            }
            fields.add(field);
        }
        return new InMemoryTableSchema(name, alias == null ? name : alias, fields);
    }

    private static FieldSchema parseField(String tableName, Object node, int index, String path) {
        Supplier<IllegalArgumentException> missingId = () -> DslErrors.schemaFieldIdRequired(tableName, index);
        Map<?, ?> field = requireMap(node, missingId);
        rejectUnknownKeys(field, path, FIELD_KEYS);
        String id = requireText(field.get("id"), path + ".id", missingId);
        String column = requireText(field.get("column"), path + ".column",
                () -> DslErrors.schemaColumnRequired(tableName, id));

        String typeName = requireText(field.get("type"), path + ".type", () -> DslErrors.schemaFieldTypeRequired(id));
        FieldType type = parseEnum(FieldType.class, typeName, ex -> DslErrors.invalidSchemaFieldType(id, typeName, ex));
        boolean queryable = enabled(field.get("queryable"), path + ".queryable");
        boolean returnable = enabled(field.get("returnable"), path + ".returnable");
        return new InMemoryFieldSchema(id, column, type, queryable, returnable);
    }

    private static List<RelationSchema> parseRelations(List<?> nodes, Set<String> tableNames) {
        List<RelationSchema> relations = new ArrayList<>();
        Set<String> relationIds = new HashSet<>();
        for (int i = 0; i < nodes.size(); i++) {
            String path = "relations[" + i + "]";
            RelationSchema relation = parseRelation(nodes.get(i), i);
            if (!relationIds.add(relation.id())) {
                throw DslErrors.duplicateSchemaDefinition(path + ".id", relation.id());
            }
            checkRelationEndpoint(tableNames, path + ".fromTable", relation.fromTable());
            checkRelationEndpoint(tableNames, path + ".toTable", relation.toTable());
            relations.add(relation);
        }
        return relations;
    }

    private static void checkRelationEndpoint(Set<String> tableNames, String path, String tableName) {
        if (!tableNames.contains(tableName)) {
            throw DslErrors.schemaTableReferenceNotFound(path, tableName);
        }
    }

    private static RelationSchema parseRelation(Object node, int index) {
        String path = "relations[" + index + "]";
        Supplier<IllegalArgumentException> missingId = () -> DslErrors.schemaRelationIdRequired(index);
        Map<?, ?> relation = requireMap(node, missingId);
        rejectUnknownKeys(relation, path, RELATION_KEYS);
        String id = requireText(relation.get("id"), path + ".id", missingId);
        String fromTable = requireRelationField(relation, path, id, "fromTable");
        String toTable = requireRelationField(relation, path, id, "toTable");
        List<RelationCondition> on = parseConditions(relation, path, id);

        Cardinality cardinality = parseCardinality(id, text(relation.get("cardinality"), path + ".cardinality"));
        JoinType defaultJoin = parseJoin(id, text(relation.get("defaultJoin"), path + ".defaultJoin"));
        return new InMemoryRelationSchema(id, fromTable, toTable, on, cardinality, defaultJoin);
    }

    private static List<RelationCondition> parseConditions(Map<?, ?> relation, String path, String id) {
        if (!relation.containsKey("on")) {
            String fromColumn = requireRelationField(relation, path, id, "fromColumn");
            String toColumn = requireRelationField(relation, path, id, "toColumn");
            return Collections.singletonList(RelationCondition.columns(fromColumn, toColumn));
        }

        String onPath = path + ".on";
        if (relation.containsKey("fromColumn") || relation.containsKey("toColumn")) {
            throw DslErrors.invalidRelationCondition(onPath, "Do not mix on with top-level fromColumn or toColumn.");
        }
        List<?> nodes = list(relation.get("on"), onPath);
        List<RelationCondition> conditions = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            conditions.add(parseCondition(nodes.get(i), onPath + "[" + i + "]"));
        }
        RelationConditions.requireKey(onPath, conditions);
        return conditions;
    }

    private static RelationCondition parseCondition(Object node, String path) {
        Map<?, ?> condition = requireMap(node, () -> DslErrors.schemaInvalidValueType(path, "a mapping"));
        rejectUnknownKeys(condition, path, CONDITION_KEYS);
        if (condition.containsKey("op") && !"eq".equalsIgnoreCase(text(condition.get("op"), path + ".op"))) {
            throw DslErrors.invalidRelationCondition(path + ".op", "Only eq is supported.");
        }
        if (condition.containsKey("fromColumn") == condition.containsKey("value")) {
            throw DslErrors.invalidRelationCondition(path, "Expected exactly one of fromColumn or value.");
        }

        String toColumn = conditionColumn(condition, path, "toColumn");
        if (condition.containsKey("fromColumn")) {
            return RelationCondition.columns(conditionColumn(condition, path, "fromColumn"), toColumn);
        }
        Object value = condition.get("value");
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) {
            throw DslErrors.schemaInvalidValueType(path + ".value", "a string, number or boolean");
        }
        return RelationCondition.fixed(toColumn, value);
    }

    private static String conditionColumn(Map<?, ?> condition, String path, String key) {
        String columnPath = path + "." + key;
        return requireText(condition.get(key), columnPath,
                () -> DslErrors.invalidRelationCondition(columnPath, "Expected a non-blank column name."));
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

    private static List<?> list(Object value, String path) {
        if (value == null) {
            return Collections.emptyList();
        }
        if (!(value instanceof List)) {
            throw DslErrors.schemaInvalidValueType(path, "a sequence");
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

    private static String text(Object value, String path) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String)) {
            throw DslErrors.schemaInvalidValueType(path, "a string");
        }
        String trimmed = ((String) value).trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireText(Object node, String path, Supplier<IllegalArgumentException> error) {
        String value = text(node, path);
        if (value == null) {
            throw error.get();
        }
        return value;
    }

    private static String requireRelationField(Map<?, ?> relation, String path, String id, String key) {
        return requireText(relation.get(key), path + "." + key, () -> DslErrors.schemaRelationFieldRequired(id, key));
    }

    private static boolean enabled(Object value, String path) {
        if (value == null) {
            return true;
        }
        if (!(value instanceof Boolean)) {
            throw DslErrors.schemaInvalidValueType(path, "a boolean");
        }
        return (Boolean) value;
    }
}
