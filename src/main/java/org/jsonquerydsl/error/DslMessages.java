package org.jsonquerydsl.error;

/**
 * 定义 DSL 错误文案模板，使用 {@code %s} 作为占位符。
 */
public final class DslMessages {

    /**
     * DSL 缺失。
     */
    public static final String DSL_REQUIRED = "A query definition is required.";
    /**
     * DSL 超长。
     */
    public static final String DSL_TOO_LONG = "The query exceeds the maximum length of %s characters (got %s).";
    /**
     * DSL 根不是对象。
     */
    public static final String DSL_OBJECT_REQUIRED = "The query definition must be a JSON object (got %s).";
    /**
     * DSL 非法 JSON。
     */
    public static final String DSL_JSON_INVALID = "Invalid query JSON: %s";
    static final String DSL_SERIALIZATION_FAILED = "Could not serialize the query as JSON.";
    /**
     * 未知键。
     */
    public static final String UNKNOWN_FIELD = "%s contains unsupported key \"%s\". Allowed keys are %s.";
    /**
     * 必填字段缺失。
     */
    public static final String REQUIRED_FIELD_MISSING = "%s is missing required field \"%s\".";
    /**
     * 字段须为字符串。
     */
    public static final String FIELD_STRING_REQUIRED = "%s.%s must be a string (got %s).";
    /**
     * 字段文本空白。
     */
    public static final String FIELD_TEXT_EMPTY = "%s.%s must not be blank.";
    /**
     * 须为字符串数组。
     */
    public static final String DSL_STRING_ARRAY_REQUIRED = "%s must be an array of strings (got %s).";
    /**
     * 字符串数组元素类型非法。
     */
    public static final String DSL_STRING_ARRAY_ITEM_TYPE_INVALID = "%s[%s] must be a string.";
    /**
     * 字符串数组元素空白。
     */
    public static final String DSL_STRING_ARRAY_ITEM_EMPTY = "%s[%s] must not be blank.";
    /**
     * 查询列表中的条目超出配置上限。
     */
    static final String QUERY_LIST_LIMIT_EXCEEDED = "%s must contain at most %s items (got %s).";
    /**
     * 配置中的查询列表上限为负数。
     */
    static final String NEGATIVE_QUERY_LIMIT = "%s must not be negative (got %s).";
    /**
     * 须为整数。
     */
    public static final String DSL_INTEGER_REQUIRED = "%s must be a 32-bit integer (got %s).";
    /**
     * 须为正整数。
     */
    public static final String DSL_POSITIVE_INTEGER_REQUIRED = "%s must be a positive integer (got %s).";
    /**
     * 缺失节点的类型描述。
     */
    public static final String NODE_KIND_MISSING = "missing";
    /**
     * JSON 对象节点类型名。
     */
    public static final String NODE_KIND_OBJECT = "object";
    /**
     * JSON 数组节点类型名。
     */
    public static final String NODE_KIND_ARRAY = "array";
    /**
     * JSON 字符串节点类型名。
     */
    public static final String NODE_KIND_STRING = "string";
    /**
     * JSON 数字节点类型名。
     */
    public static final String NODE_KIND_NUMBER = "number";
    /**
     * JSON 布尔节点类型名。
     */
    public static final String NODE_KIND_BOOLEAN = "boolean";
    /**
     * JSON null 节点类型名。
     */
    public static final String NODE_KIND_NULL = "null";

    /**
     * joins 须为数组且有上限。
     */
    public static final String JOINS_ARRAY_REQUIRED = "joins must be an array with at most %s entries.";
    /**
     * 单个 join 须为对象。
     */
    public static final String JOIN_OBJECT_REQUIRED = "Each join must be a JSON object.";
    /**
     * orderBy 须为数组。
     */
    public static final String ORDER_BY_ARRAY_REQUIRED = "orderBy must be an array.";
    /**
     * 排序项为 null。
     */
    public static final String ORDER_ITEM_NULL_NOT_ALLOWED = "%s must not be null.";
    /**
     * 排序项类型非法。
     */
    public static final String ORDER_ITEM_TYPE_INVALID = "%s must be a string or object (got %s).";
    /**
     * 排序简写为空。
     */
    public static final String ORDER_TEXT_EMPTY = "%s must not be blank.";
    /**
     * 排序简写非法。
     */
    public static final String ORDER_TEXT_INVALID = "%s has invalid sort expression \"%s\".";
    /**
     * direction 类型非法。
     */
    public static final String ORDER_DIRECTION_TYPE_INVALID = "%s.direction must be a string (got %s).";
    /**
     * direction 空白。
     */
    public static final String ORDER_DIRECTION_EMPTY = "%s.direction must not be blank.";
    /**
     * direction 取值非法。
     */
    public static final String ORDER_DIRECTION_INVALID = "%s.direction must be ASC or DESC (got \"%s\").";

    /**
     * 条件深度超限。
     */
    public static final String CONDITION_DEPTH_EXCEEDED = "%s exceeds the maximum condition depth of %s.";
    /**
     * 条件须为对象。
     */
    public static final String CONDITION_OBJECT_REQUIRED = "%s must be a condition object (got %s).";
    /**
     * 条件类型非法。
     */
    public static final String CONDITION_TYPE_INVALID = "%s has unsupported condition type \"%s\".";
    /**
     * and/or 的 items 非法。
     */
    public static final String CONDITION_ITEMS_REQUIRED = "%s.items must be a non-empty array.";
    /**
     * not 的 item 非法。
     */
    public static final String NOT_CONDITION_OBJECT_REQUIRED = "%s.item must be an object.";
    /**
     * 列表运算符误用 value。
     */
    public static final String OPERATOR_VALUES_REQUIRED = "%s requires \"values\" for operator \"%s\". Omit \"value\".";
    /**
     * 列表运算符 values 须为数组。
     */
    public static final String OPERATOR_VALUES_ARRAY_REQUIRED = "%s.values must be an array for operator \"%s\".";
    /**
     * IN 和 NOT_IN 的取值列表须为非空。
     */
    static final String OPERATOR_VALUES_EMPTY = "%s.values must not be empty for operator \"%s\".";
    /**
     * IN 和 NOT_IN 的取值个数超出限制。
     */
    static final String OPERATOR_VALUES_LIMIT_EXCEEDED =
            "%s.values must contain at most %s items for operator \"%s\" (got %s).";
    /**
     * 运算符的取值个数不符。
     */
    public static final String OPERATOR_VALUE_COUNT_INVALID = "%s requires exactly %s values for operator \"%s\" (got %s).";
    /**
     * 标量运算符须给标量 value。
     */
    public static final String OPERATOR_SCALAR_VALUE_REQUIRED = "%s requires a scalar \"value\" for operator \"%s\".";
    /**
     * 非列表运算符误用 values。
     */
    public static final String OPERATOR_VALUES_FORBIDDEN = "%s must omit \"values\" for operator \"%s\".";
    /**
     * 无值运算符误用 value。
     */
    public static final String OPERATOR_VALUE_FORBIDDEN = "%s must omit \"value\" for operator \"%s\".";
    /**
     * 标量运算符缺 value。
     */
    public static final String OPERATOR_VALUE_REQUIRED = "%s requires \"value\" for operator \"%s\".";
    /**
     * 标量取值为 null。
     */
    public static final String SCALAR_NULL_NOT_ALLOWED = "%s must not be null.";
    /**
     * 标量取值类型非法。
     */
    public static final String SCALAR_TYPE_INVALID = "%s must be a string or number (got %s).";
    /**
     * 未知运算符。
     */
    public static final String OPERATOR_UNKNOWN = "Unsupported operator \"%s\".";
    /**
     * 运算符重复注册。
     */
    public static final String OPERATOR_DUPLICATE = "Operator \"%s\" is already registered.";

    /**
     * 查询定义缺失。
     */
    public static final String QUERY_DEFINITION_REQUIRED = "The query definition is required.";
    /**
     * 引擎未提供元数据来源。
     */
    public static final String SCHEMA_REQUIRED = "A QuerySchema is required to build the DSL engine.";
    public static final String TABLE_NAMING_REQUIRED = "table naming";
    public static final String QUERY_LIMITS_REQUIRED = "query limits";
    public static final String ALIAS_PROVIDER_REQUIRED = "alias provider";
    /**
     * countMode 取值非法。
     */
    public static final String COUNT_MODE_INVALID = "countMode must be EXACT or NONE.";
    /**
     * select 与 metrics 不可同时指定。
     */
    static final String SELECT_WITH_METRICS =
            "query.select must be empty when query.metrics is specified. Use query.groupBy to select grouping fields.";
    /**
     * 表不存在。
     */
    public static final String TABLE_NOT_FOUND = "Table \"%s\" was not found.";
    /**
     * 字段不存在。
     */
    public static final String FIELD_NOT_FOUND = "Field \"%s.%s\" was not found.";
    /**
     * 字段不可查询。
     */
    public static final String FIELD_NOT_QUERYABLE = "Field \"%s.%s\" is unavailable for filtering, grouping, or sorting.";
    /**
     * 字段不可作为结果列。
     */
    public static final String FIELD_NOT_RETURNABLE = "Field \"%s\" is unavailable for projection.";
    /**
     * 结果列标签重复。
     */
    static final String RESULT_COLUMN_DUPLICATE = "Result column label \"%s\" is used more than once.";
    /**
     * 表没有可返回字段。
     */
    public static final String NO_RETURNABLE_FIELDS = "Table \"%s\" has no returnable fields.";
    /**
     * 关系不存在。
     */
    public static final String RELATION_NOT_FOUND = "Relation \"%s\" was not found.";
    static final String JOIN_SOURCE_NOT_FOUND = "Join source \"%s\" for relation \"%s\" was not found.";
    static final String JOIN_ITEM_NULL_NOT_ALLOWED = "%s must not be null.";
    static final String JOIN_SOURCE_TABLE_MISMATCH =
            "Join source \"%s\" for relation \"%s\" refers to table \"%s\". Expected \"%s\".";
    static final String JOIN_REFERENCE_DUPLICATE = "Join reference \"%s\" is already in use.";
    static final String SQL_TABLE_ALIAS_INVALID =
            "SQL alias \"%s\" for table \"%s\" must be a single identifier matching [A-Za-z_][A-Za-z0-9_]*.";
    static final String SQL_TABLE_QUALIFIER_DUPLICATE =
            "SQL table qualifier %s is already in use. Use distinct aliases for repeated table references.";
    static final String EXISTS_SOURCE_NOT_FOUND = "EXISTS relation \"%s\" requires source table \"%s\" in scope.";
    static final String EXISTS_SOURCE_AMBIGUOUS = "EXISTS relation \"%s\" has multiple sources for table \"%s\".";
    static final String JOIN_TYPE_INVALID = "Invalid join type \"%s\" for relation \"%s\".";
    static final String JOIN_TYPE_UNSUPPORTED =
            "Join type \"%s\" for relation \"%s\" is not supported by the configured SQL dialect.";
    static final String CONDITION_KIND_UNSUPPORTED = "Unsupported condition kind \"%s\".";
    /**
     * 指标不支持。
     */
    public static final String METRIC_UNKNOWN = "Unsupported metric \"%s\".";
    static final String METRIC_FIELD_TYPE_INVALID =
            "Metric \"%s\" does not support field type %s. Expected one of %s.";
    /**
     * 分组查询须包含统计指标。
     */
    public static final String GROUP_BY_REQUIRES_METRICS = "A non-empty groupBy requires at least one metric.";
    /**
     * having 只能用于包含统计指标的查询。
     */
    public static final String HAVING_REQUIRES_METRICS = "having requires at least one metric.";
    /**
     * 绑定参数超限。
     */
    public static final String PARAM_LIMIT_EXCEEDED = "The limit of %s bound parameters has been reached (current count %s).";
    /**
     * having 引用非法。
     */
    public static final String HAVING_REF_INVALID = "having can only reference a selected metric or grouping field (got \"%s\").";
    /**
     * EXISTS 只能用于行筛选。
     */
    static final String EXISTS_REQUIRES_WHERE = "%s can only use exists in a row filter.";
    /**
     * EXISTS 只允许一个可选的内部 WHERE 条件。
     */
    static final String EXISTS_WHERE_COUNT_INVALID = "%s.where accepts at most one condition object.";
    /**
     * 聚合排序只能引用分组字段或所选指标。
     */
    static final String AGGREGATE_ORDER_REF_INVALID =
            "orderBy can only reference a selected metric or grouping field in an aggregate query (got \"%s\").";
    /**
     * 聚合查询缺 groupBy。
     */
    public static final String AGGREGATE_NEEDS_GROUP_BY = "Selected field \"%s\" must also appear in groupBy for an aggregate query.";
    /**
     * IN 取值超限。
     */
    public static final String IN_ITEMS_EXCEEDED = "%s exceeds the limit of %s values (got %s).";

    /**
     * 每页条数超限截断提示。
     */
    public static final String PAGE_SIZE_TRUNCATED = "每页条数超过上限，已截断为 %s";
    /**
     * 分页偏移超硬上限。
     */
    public static final String OFFSET_EXCEEDED = "The page offset exceeds %s. Reduce pageNum or pageSize.";

    public static final String SCHEMA_TEXT_REQUIRED = "QuerySchema YAML text is required.";
    public static final String SCHEMA_STREAM_REQUIRED = "A QuerySchema YAML input stream is required.";
    public static final String SCHEMA_PATH_REQUIRED = "A QuerySchema YAML file path is required.";
    public static final String SCHEMA_RESOURCE_REQUIRED = "A QuerySchema YAML classpath resource is required.";
    /**
     * YAML 根不是映射。
     */
    public static final String SCHEMA_ROOT_MAP_REQUIRED = "The QuerySchema YAML root must be a mapping.";
    /**
     * YAML 元数据键未声明。
     */
    static final String SCHEMA_KEY_UNKNOWN = "QuerySchema YAML %s contains unknown key \"%s\".";
    /**
     * YAML 元数据值类型与要求不符。
     */
    static final String SCHEMA_VALUE_TYPE_INVALID = "QuerySchema YAML %s must be %s.";
    static final String SCHEMA_MAPPING = "a mapping";
    static final String SCHEMA_SEQUENCE = "a sequence";
    static final String SCHEMA_STRING = "a string";
    static final String SCHEMA_BOOLEAN = "a boolean";
    static final String SCHEMA_SCALAR = "a string, number or boolean";
    /**
     * YAML 元数据定义标识重复。
     */
    static final String SCHEMA_DEFINITION_DUPLICATE = "QuerySchema YAML %s repeats definition \"%s\".";
    /**
     * YAML 关系端点引用了未定义的表。
     */
    static final String SCHEMA_TABLE_REFERENCE_NOT_FOUND = "QuerySchema YAML %s references undefined table \"%s\".";
    /**
     * 缺少 tables 段。
     */
    public static final String SCHEMA_TABLES_MISSING = "QuerySchema YAML requires a non-empty tables section.";
    /**
     * 表缺少 name。
     */
    public static final String SCHEMA_TABLE_NAME_REQUIRED = "tables[%s] requires a name.";
    /**
     * 字段缺少 id。
     */
    public static final String SCHEMA_FIELD_ID_REQUIRED = "Table \"%s\" requires an id for fields[%s].";
    /**
     * 字段缺少 column。
     */
    public static final String SCHEMA_FIELD_COLUMN_REQUIRED = "Field \"%s.%s\" requires a column.";
    /**
     * 字段类型不合法。
     */
    public static final String SCHEMA_TYPE_INVALID = "Field \"%s\" has invalid type \"%s\". "
            + "Expected STRING, INTEGER, DECIMAL, DATE, TIMESTAMP, or BOOLEAN.";
    /**
     * 关系缺少标识。
     */
    public static final String SCHEMA_RELATION_ID_REQUIRED = "relations[%s] requires an id.";
    /**
     * 关系缺少必要字段。
     */
    public static final String SCHEMA_RELATION_FIELD_REQUIRED = "Relation \"%s\" requires %s.";
    /**
     * 关系条件错误，路径可来自 Java 参数或 YAML 字段。
     */
    private static final String RELATION_CONDITION_PREFIX = "Invalid relation condition at %s: ";
    static final String RELATION_COLUMN_REQUIRED = RELATION_CONDITION_PREFIX + "Expected a non-blank column name.";
    static final String RELATION_VALUE_INVALID = RELATION_CONDITION_PREFIX + "Expected " + SCHEMA_SCALAR + ".";
    static final String RELATION_CONDITIONS_REQUIRED = RELATION_CONDITION_PREFIX + "Expected a non-empty list.";
    static final String RELATION_CONDITION_NULL = RELATION_CONDITION_PREFIX + "Conditions cannot be null.";
    static final String RELATION_KEY_REQUIRED = RELATION_CONDITION_PREFIX + "At least one column pair is required.";
    static final String RELATION_CONDITIONS_MIXED =
            RELATION_CONDITION_PREFIX + "Do not mix on with top-level fromColumn or toColumn.";
    static final String RELATION_OPERATOR_INVALID = RELATION_CONDITION_PREFIX + "Only eq is supported.";
    static final String RELATION_OPERAND_INVALID =
            RELATION_CONDITION_PREFIX + "Expected exactly one of fromColumn or value.";
    /**
     * 默认连接类型不合法。
     */
    public static final String SCHEMA_JOIN_TYPE_INVALID = "Relation \"%s\" has invalid defaultJoin \"%s\".";
    /**
     * 基数类型不合法。
     */
    public static final String SCHEMA_CARDINALITY_INVALID = "Relation \"%s\" has invalid cardinality \"%s\".";
    /**
     * YAML 解析失败。
     */
    public static final String SCHEMA_PARSE_FAILED = "Could not parse QuerySchema YAML: %s";
    static final String SCHEMA_READ_FAILED = "Could not read QuerySchema YAML: %s";
    static final String SCHEMA_RESOURCE_MISSING = "QuerySchema YAML resource \"%s\" was not found.";

    private DslMessages() {
    }
}
