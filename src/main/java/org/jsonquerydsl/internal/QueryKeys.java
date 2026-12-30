package org.jsonquerydsl.internal;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 查询 JSON 的字段、允许的键集及解析与校验共用的路径。
 */
public final class QueryKeys {

    public static final String TABLE = "table";
    public static final String JOINS = "joins";
    public static final String SELECT = "select";
    public static final String WHERE = "where";
    public static final String GROUP_BY = "groupBy";
    public static final String METRICS = "metrics";
    public static final String HAVING = "having";
    public static final String ORDER_BY = "orderBy";
    public static final String PAGE_NUM = "pageNum";
    public static final String PAGE_SIZE = "pageSize";
    public static final String COUNT_MODE = "countMode";
    public static final String COUNT_EXACT = "EXACT";
    public static final String COUNT_NONE = "NONE";

    public static final String RELATION = "relation";
    public static final String ALIAS = "alias";
    public static final String FROM = "from";
    public static final String ROOT_REFERENCE = "root";
    public static final String TYPE = "type";
    public static final String FIELD = "field";
    public static final String DIRECTION = "direction";
    public static final String ASC = "ASC";
    public static final String DESC = "DESC";
    public static final String ITEMS = "items";
    public static final String ITEM = "item";
    public static final String OP = "op";
    public static final String VALUE = "value";
    public static final String VALUES = "values";

    public static final Set<String> ROOT_KEYS = keys(
            TABLE, JOINS, SELECT, WHERE, GROUP_BY, METRICS, HAVING, ORDER_BY, PAGE_NUM, PAGE_SIZE, COUNT_MODE
    );
    public static final Set<String> JOIN_KEYS = keys(RELATION, ALIAS, FROM, TYPE);
    public static final Set<String> ORDER_KEYS = keys(FIELD, DIRECTION);
    public static final Set<String> GROUP_KEYS = keys(TYPE, ITEMS);
    public static final Set<String> NOT_KEYS = keys(TYPE, ITEM);
    public static final Set<String> COMPARE_KEYS = keys(TYPE, FIELD, OP, VALUE, VALUES);
    public static final Set<String> EXISTS_KEYS = keys(TYPE, RELATION, WHERE);

    public static final String CONDITION = "condition";
    public static final String QUERY_PATH = "query";
    public static final String JOINS_PATH = KeyPath.child(QUERY_PATH, JOINS);
    public static final String SELECT_PATH = KeyPath.child(QUERY_PATH, SELECT);
    public static final String WHERE_PATH = KeyPath.child(QUERY_PATH, WHERE);
    public static final String GROUP_BY_PATH = KeyPath.child(QUERY_PATH, GROUP_BY);
    public static final String METRICS_PATH = KeyPath.child(QUERY_PATH, METRICS);
    public static final String HAVING_PATH = KeyPath.child(QUERY_PATH, HAVING);
    public static final String ORDER_BY_PATH = KeyPath.child(QUERY_PATH, ORDER_BY);

    private QueryKeys() {
    }

    /**
     * 去掉 Java 查询标识符两端的空白，保留 null 供缺省值处理或必填校验。
     */
    public static String trimReference(String reference) {
        return reference == null ? null : reference.trim();
    }

    /**
     * 按声明顺序构造只读键集。
     */
    private static Set<String> keys(String... names) {
        Set<String> set = new LinkedHashSet<>();
        Collections.addAll(set, names);
        return Collections.unmodifiableSet(set);
    }
}
