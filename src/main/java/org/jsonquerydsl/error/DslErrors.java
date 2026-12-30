package org.jsonquerydsl.error;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.Set;

import static org.jsonquerydsl.error.DslText.format;
import static org.jsonquerydsl.error.DslText.nodeKind;

/**
 * Builds contextual DSL exceptions at the point where validation fails.
 */
public final class DslErrors {

    private DslErrors() {
    }

    public static IllegalArgumentException queryTooLong(int limit, int length) {
        return invalid(DslMessages.DSL_TOO_LONG, limit, length);
    }

    public static IllegalArgumentException queryObjectRequired(JsonNode node) {
        return invalid(DslMessages.DSL_OBJECT_REQUIRED, nodeKind(node));
    }

    public static IllegalArgumentException querySerializationFailed(Exception cause) {
        return wrap(cause, DslMessages.DSL_SERIALIZATION_FAILED);
    }

    public static IllegalArgumentException invalidJson(Exception cause) {
        return wrap(cause, DslMessages.DSL_JSON_INVALID, cause.getMessage());
    }

    public static IllegalArgumentException unknownKey(String path, String key, Set<String> allowed) {
        return invalid(DslMessages.UNKNOWN_FIELD, path, key, DslText.joinKeys(allowed));
    }

    public static IllegalArgumentException missingField(String path, String key) {
        return invalid(DslMessages.REQUIRED_FIELD_MISSING, path, key);
    }

    public static IllegalArgumentException fieldMustBeString(String path, String key, JsonNode node) {
        return invalid(DslMessages.FIELD_STRING_REQUIRED, path, key, nodeKind(node));
    }

    public static IllegalArgumentException blankField(String path, String key) {
        return invalid(DslMessages.FIELD_TEXT_EMPTY, path, key);
    }

    public static IllegalArgumentException stringArrayRequired(String key, JsonNode node) {
        return invalid(DslMessages.DSL_STRING_ARRAY_REQUIRED, key, nodeKind(node));
    }

    public static IllegalArgumentException nonStringArrayItem(String key, int index) {
        return invalid(DslMessages.DSL_STRING_ARRAY_ITEM_TYPE_INVALID, key, index);
    }

    public static IllegalArgumentException blankArrayItem(String key, int index) {
        return invalid(DslMessages.DSL_STRING_ARRAY_ITEM_EMPTY, key, index);
    }

    /**
     * 报告查询列表中的条目超出配置上限。
     */
    public static IllegalArgumentException queryListLimitExceeded(String path, int limit, int actual) {
        return invalid(DslMessages.QUERY_LIST_LIMIT_EXCEEDED, path, limit, actual);
    }

    /**
     * 报告配置中的负数查询列表上限。
     */
    public static IllegalArgumentException negativeQueryLimit(String name, int limit) {
        return invalid(DslMessages.NEGATIVE_QUERY_LIMIT, name, limit);
    }

    public static IllegalArgumentException integerRequired(String key, JsonNode node) {
        return invalid(DslMessages.DSL_INTEGER_REQUIRED, key, node.asText());
    }

    public static IllegalArgumentException positiveIntegerRequired(String key, int value) {
        return invalid(DslMessages.DSL_POSITIVE_INTEGER_REQUIRED, key, value);
    }

    public static IllegalArgumentException invalidJoins(int limit) {
        return invalid(DslMessages.JOINS_ARRAY_REQUIRED, limit);
    }

    public static IllegalArgumentException nullOrderItem(String path) {
        return invalid(DslMessages.ORDER_ITEM_NULL_NOT_ALLOWED, path);
    }

    public static IllegalArgumentException invalidOrderItem(String path, JsonNode node) {
        return invalid(DslMessages.ORDER_ITEM_TYPE_INVALID, path, nodeKind(node));
    }

    public static IllegalArgumentException blankOrderText(String path) {
        return invalid(DslMessages.ORDER_TEXT_EMPTY, path);
    }

    public static IllegalArgumentException invalidOrderText(String path, String text) {
        return invalid(DslMessages.ORDER_TEXT_INVALID, path, text);
    }

    public static IllegalArgumentException orderDirectionMustBeString(String path, JsonNode node) {
        return invalid(DslMessages.ORDER_DIRECTION_TYPE_INVALID, path, nodeKind(node));
    }

    public static IllegalArgumentException blankOrderDirection(String path) {
        return invalid(DslMessages.ORDER_DIRECTION_EMPTY, path);
    }

    public static IllegalArgumentException invalidOrderDirection(String path, String direction) {
        return invalid(DslMessages.ORDER_DIRECTION_INVALID, path, direction);
    }

    public static IllegalArgumentException conditionDepthExceeded(String path, int limit) {
        return invalid(DslMessages.CONDITION_DEPTH_EXCEEDED, path, limit);
    }

    public static IllegalArgumentException conditionObjectRequired(String path, JsonNode node) {
        return invalid(DslMessages.CONDITION_OBJECT_REQUIRED, path, nodeKind(node));
    }

    /**
     * 报告程序化条件树中的空节点。
     */
    public static IllegalArgumentException nullCondition(String path) {
        return invalid(DslMessages.CONDITION_OBJECT_REQUIRED, path, DslMessages.NODE_KIND_NULL);
    }

    public static IllegalArgumentException invalidConditionType(String path, String type) {
        return invalid(DslMessages.CONDITION_TYPE_INVALID, path, type);
    }

    public static IllegalArgumentException conditionItemsRequired(String path) {
        return invalid(DslMessages.CONDITION_ITEMS_REQUIRED, path);
    }

    public static IllegalArgumentException notItemRequired(String path) {
        return invalid(DslMessages.NOT_CONDITION_OBJECT_REQUIRED, path);
    }

    public static IllegalArgumentException operatorRequiresValues(String path, String operator) {
        return invalid(DslMessages.OPERATOR_VALUES_REQUIRED, path, operator);
    }

    public static IllegalArgumentException operatorValuesMustBeArray(String path, String operator) {
        return invalid(DslMessages.OPERATOR_VALUES_ARRAY_REQUIRED, path, operator);
    }

    public static IllegalArgumentException emptyOperatorValues(String path, String operator) {
        return invalid(DslMessages.OPERATOR_VALUES_EMPTY, path, operator);
    }

    /**
     * 报告列表运算符的取值超限。
     */
    public static IllegalArgumentException operatorValuesLimitExceeded(String path, String operator, int limit, int count) {
        return invalid(DslMessages.OPERATOR_VALUES_LIMIT_EXCEEDED, path, limit, operator, count);
    }

    public static IllegalArgumentException invalidOperatorValueCount(String path, String operator, int expected, int count) {
        return invalid(DslMessages.OPERATOR_VALUE_COUNT_INVALID, path, expected, operator, count);
    }

    public static IllegalArgumentException unexpectedOperatorValues(String path, String operator, boolean expectsScalar) {
        String template = expectsScalar ? DslMessages.OPERATOR_SCALAR_VALUE_REQUIRED : DslMessages.OPERATOR_VALUES_FORBIDDEN;
        return invalid(template, path, operator);
    }

    public static IllegalArgumentException unexpectedOperatorValue(String path, String operator) {
        return invalid(DslMessages.OPERATOR_VALUE_FORBIDDEN, path, operator);
    }

    public static IllegalArgumentException operatorRequiresValue(String path, String operator) {
        return invalid(DslMessages.OPERATOR_VALUE_REQUIRED, path, operator);
    }

    public static IllegalArgumentException nullScalar(String path) {
        return invalid(DslMessages.SCALAR_NULL_NOT_ALLOWED, path);
    }

    public static IllegalArgumentException invalidScalarType(String path, JsonNode node) {
        return invalid(DslMessages.SCALAR_TYPE_INVALID, path, nodeKind(node));
    }

    public static IllegalArgumentException unknownOperator(String symbol) {
        return invalid(DslMessages.OPERATOR_UNKNOWN, symbol);
    }

    public static IllegalArgumentException duplicateOperator(String symbol) {
        return invalid(DslMessages.OPERATOR_DUPLICATE, symbol);
    }

    /**
     * 报告同时指定行查询投影和聚合指标。
     */
    public static IllegalArgumentException selectWithMetrics() {
        return invalid(DslMessages.SELECT_WITH_METRICS);
    }

    public static IllegalArgumentException tableNotFound(String table) {
        return invalid(DslMessages.TABLE_NOT_FOUND, table);
    }

    public static IllegalArgumentException fieldNotFound(String alias, String field) {
        return invalid(DslMessages.FIELD_NOT_FOUND, alias, field);
    }

    public static IllegalArgumentException fieldNotQueryable(String alias, String field) {
        return invalid(DslMessages.FIELD_NOT_QUERYABLE, alias, field);
    }

    public static IllegalArgumentException fieldNotReturnable(String field) {
        return invalid(DslMessages.FIELD_NOT_RETURNABLE, field);
    }

    /**
     * 报告重复的结果列标签。
     */
    public static IllegalArgumentException duplicateResultColumn(String label) {
        return invalid(DslMessages.RESULT_COLUMN_DUPLICATE, label);
    }

    public static IllegalArgumentException noReturnableFields(String table) {
        return invalid(DslMessages.NO_RETURNABLE_FIELDS, table);
    }

    public static IllegalArgumentException relationNotFound(String relation) {
        return invalid(DslMessages.RELATION_NOT_FOUND, relation);
    }

    public static IllegalArgumentException joinSourceNotFound(String relation, String source) {
        return invalid(DslMessages.JOIN_SOURCE_NOT_FOUND, source, relation);
    }

    /**
     * 报告程序化连接列表中的空项。
     */
    public static IllegalArgumentException nullJoinItem(String path) {
        return invalid(DslMessages.JOIN_ITEM_NULL_NOT_ALLOWED, path);
    }

    public static IllegalArgumentException joinSourceTableMismatch(
            String relation, String source, String actualTable, String expectedTable
    ) {
        return invalid(DslMessages.JOIN_SOURCE_TABLE_MISMATCH, source, relation, actualTable, expectedTable);
    }

    public static IllegalArgumentException duplicateJoinReference(String reference) {
        return invalid(DslMessages.JOIN_REFERENCE_DUPLICATE, reference);
    }

    public static IllegalArgumentException invalidSqlTableAlias(String table, String alias) {
        return invalid(DslMessages.SQL_TABLE_ALIAS_INVALID, alias, table);
    }

    public static IllegalArgumentException duplicateSqlTableQualifier(String qualifier) {
        return invalid(DslMessages.SQL_TABLE_QUALIFIER_DUPLICATE, qualifier);
    }

    public static IllegalArgumentException existsSourceNotFound(String relation, String table) {
        return invalid(DslMessages.EXISTS_SOURCE_NOT_FOUND, relation, table);
    }

    public static IllegalArgumentException existsSourceAmbiguous(String relation, String table) {
        return invalid(DslMessages.EXISTS_SOURCE_AMBIGUOUS, relation, table);
    }

    public static IllegalArgumentException invalidJoinType(String relation, String type, IllegalArgumentException cause) {
        return wrap(cause, DslMessages.JOIN_TYPE_INVALID, type, relation);
    }

    /**
     * 报告当前 SQL 方言不支持的连接类型。
     */
    public static IllegalArgumentException unsupportedJoinType(String relation, String type) {
        return invalid(DslMessages.JOIN_TYPE_UNSUPPORTED, type, relation);
    }

    public static IllegalStateException unsupportedConditionKind(Enum<?> kind) {
        return new IllegalStateException(format(DslMessages.CONDITION_KIND_UNSUPPORTED, kind));
    }

    public static IllegalArgumentException unknownMetric(String metric) {
        return invalid(DslMessages.METRIC_UNKNOWN, metric);
    }

    /**
     * 报告聚合指标与源字段类型不兼容。
     */
    public static IllegalArgumentException invalidMetricFieldType(
            String metric, Enum<?> actual, Set<? extends Enum<?>> supported
    ) {
        return invalid(DslMessages.METRIC_FIELD_TYPE_INVALID, metric, actual, supported);
    }

    public static IllegalArgumentException parameterLimitExceeded(int limit, int count) {
        return invalid(DslMessages.PARAM_LIMIT_EXCEEDED, limit, count);
    }

    public static IllegalArgumentException invalidHavingReference(String reference) {
        return invalid(DslMessages.HAVING_REF_INVALID, reference);
    }

    /**
     * 报告聚合条件中仅适用于行筛选的 EXISTS 节点。
     */
    public static IllegalArgumentException existsRequiresWhere(String path) {
        return invalid(DslMessages.EXISTS_REQUIRES_WHERE, path);
    }

    /**
     * 报告 EXISTS 包含多条内部过滤条件。
     */
    public static IllegalArgumentException existsWhereCount(String path) {
        return invalid(DslMessages.EXISTS_WHERE_COUNT_INVALID, path);
    }

    /**
     * 报告聚合排序中既非分组字段也非所选指标的引用。
     */
    public static IllegalArgumentException invalidAggregateOrderReference(String reference) {
        return invalid(DslMessages.AGGREGATE_ORDER_REF_INVALID, reference);
    }

    public static IllegalArgumentException offsetExceeded(long limit) {
        return invalid(DslMessages.OFFSET_EXCEEDED, limit);
    }

    public static IllegalArgumentException yamlReadFailed(IOException cause) {
        return wrap(cause, DslMessages.SCHEMA_READ_FAILED, cause.getMessage());
    }

    public static IllegalArgumentException yamlParseFailed(RuntimeException cause) {
        return wrap(cause, DslMessages.SCHEMA_PARSE_FAILED, cause.getMessage());
    }

    /**
     * 报告 YAML 元数据在指定路径使用了未知键。
     */
    public static IllegalArgumentException schemaUnknownKey(String path, Object key) {
        return invalid(DslMessages.SCHEMA_KEY_UNKNOWN, path, key);
    }

    /**
     * 报告 YAML 元数据在指定路径使用了错误的值类型。
     */
    public static IllegalArgumentException schemaInvalidValueType(String path, String expectedType) {
        return invalid(DslMessages.SCHEMA_VALUE_TYPE_INVALID, path, expectedType);
    }

    public static IllegalArgumentException schemaMappingRequired(String path) {
        return schemaInvalidValueType(path, DslMessages.SCHEMA_MAPPING);
    }

    public static IllegalArgumentException schemaSequenceRequired(String path) {
        return schemaInvalidValueType(path, DslMessages.SCHEMA_SEQUENCE);
    }

    public static IllegalArgumentException schemaStringRequired(String path) {
        return schemaInvalidValueType(path, DslMessages.SCHEMA_STRING);
    }

    public static IllegalArgumentException schemaBooleanRequired(String path) {
        return schemaInvalidValueType(path, DslMessages.SCHEMA_BOOLEAN);
    }

    public static IllegalArgumentException schemaScalarRequired(String path) {
        return schemaInvalidValueType(path, DslMessages.SCHEMA_SCALAR);
    }

    /**
     * 报告 YAML 元数据在指定路径重复使用了定义标识。
     */
    public static IllegalArgumentException duplicateSchemaDefinition(String path, String id) {
        return invalid(DslMessages.SCHEMA_DEFINITION_DUPLICATE, path, id);
    }

    /**
     * 报告 YAML 关系端点引用了未定义的表。
     */
    public static IllegalArgumentException schemaTableReferenceNotFound(String path, String table) {
        return invalid(DslMessages.SCHEMA_TABLE_REFERENCE_NOT_FOUND, path, table);
    }

    public static IllegalArgumentException schemaResourceMissing(String resource) {
        return invalid(DslMessages.SCHEMA_RESOURCE_MISSING, resource);
    }

    public static IllegalArgumentException schemaTableNameRequired(int index) {
        return invalid(DslMessages.SCHEMA_TABLE_NAME_REQUIRED, index);
    }

    public static IllegalArgumentException schemaFieldIdRequired(String table, int index) {
        return invalid(DslMessages.SCHEMA_FIELD_ID_REQUIRED, table, index);
    }

    public static IllegalArgumentException schemaColumnRequired(String table, String field) {
        return invalid(DslMessages.SCHEMA_FIELD_COLUMN_REQUIRED, table, field);
    }

    public static IllegalArgumentException schemaFieldTypeRequired(String field) {
        return invalid(DslMessages.SCHEMA_TYPE_INVALID, field, DslMessages.NODE_KIND_MISSING);
    }

    public static IllegalArgumentException invalidSchemaFieldType(String field, String type, IllegalArgumentException cause) {
        return wrap(cause, DslMessages.SCHEMA_TYPE_INVALID, field, type);
    }

    public static IllegalArgumentException schemaRelationIdRequired(int index) {
        return invalid(DslMessages.SCHEMA_RELATION_ID_REQUIRED, index);
    }

    public static IllegalArgumentException schemaRelationFieldRequired(String relation, String field) {
        return invalid(DslMessages.SCHEMA_RELATION_FIELD_REQUIRED, relation, field);
    }

    public static IllegalArgumentException relationColumnRequired(String path) {
        return invalid(DslMessages.RELATION_COLUMN_REQUIRED, path);
    }

    public static IllegalArgumentException invalidRelationValue(String path) {
        return invalid(DslMessages.RELATION_VALUE_INVALID, path);
    }

    public static IllegalArgumentException relationConditionsRequired(String path) {
        return invalid(DslMessages.RELATION_CONDITIONS_REQUIRED, path);
    }

    public static IllegalArgumentException nullRelationCondition(String path) {
        return invalid(DslMessages.RELATION_CONDITION_NULL, path);
    }

    public static IllegalArgumentException relationKeyRequired(String path) {
        return invalid(DslMessages.RELATION_KEY_REQUIRED, path);
    }

    public static IllegalArgumentException mixedRelationConditions(String path) {
        return invalid(DslMessages.RELATION_CONDITIONS_MIXED, path);
    }

    public static IllegalArgumentException invalidRelationOperator(String path) {
        return invalid(DslMessages.RELATION_OPERATOR_INVALID, path);
    }

    public static IllegalArgumentException invalidRelationOperand(String path) {
        return invalid(DslMessages.RELATION_OPERAND_INVALID, path);
    }

    public static IllegalArgumentException invalidSchemaCardinality(String relation, String value, IllegalArgumentException cause) {
        return wrap(cause, DslMessages.SCHEMA_CARDINALITY_INVALID, relation, value);
    }

    public static IllegalArgumentException invalidSchemaJoinType(String relation, String value, IllegalArgumentException cause) {
        return wrap(cause, DslMessages.SCHEMA_JOIN_TYPE_INVALID, relation, value);
    }

    private static IllegalArgumentException invalid(String template, Object... arguments) {
        return new IllegalArgumentException(format(template, arguments));
    }

    private static IllegalArgumentException wrap(Throwable cause, String template, Object... arguments) {
        return new IllegalArgumentException(format(template, arguments), cause);
    }
}
