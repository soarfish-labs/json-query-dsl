package org.jsonquerydsl;

import org.jsonquerydsl.ast.FilterNode;
import org.jsonquerydsl.ast.JoinSpec;
import org.jsonquerydsl.ast.OrderSpec;
import org.jsonquerydsl.ast.QuerySpec;
import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.internal.QueryKeys;
import org.jsonquerydsl.schema.JoinType;

import java.util.ArrayList;
import java.util.List;

import static org.jsonquerydsl.internal.QueryKeys.trimReference;

/**
 * 用 Java 构造结构化查询，交给 {@link DslEngine#compile(QuerySpec)} 编译。
 * 构建器可重复使用，列表按调用顺序追加，多次指定的同类条件以 AND 连接。
 */
public final class QueryBuilder {

    private final QuerySpec draft = new QuerySpec();
    private final List<FilterNode> where = new ArrayList<>();
    private final List<FilterNode> having = new ArrayList<>();

    private QueryBuilder(String table) {
        draft.setTable(trimReference(table));
    }

    /**
     * 从元数据中的主表开始构建查询。
     */
    public static QueryBuilder from(String table) {
        return new QueryBuilder(table);
    }

    /**
     * 追加明细字段，不能与聚合指标混用。
     */
    public QueryBuilder select(String... fields) {
        append(draft.select(), fields, QueryKeys.SELECT_PATH);
        return this;
    }

    /**
     * 按关系的默认连接类型连接主表，使用关系标识引用目标表。
     */
    public QueryBuilder join(String relation) {
        return join(relation, null, null, null);
    }

    /**
     * 指定关系、目标别名、来源和连接类型。来源可引用之前的连接。
     * 三个可选参数传 null 时分别使用关系标识、主表和关系的默认连接类型。
     */
    public QueryBuilder join(String relation, String alias, String from, JoinType type) {
        draft.joins().add(new JoinSpec(trimReference(relation), trimReference(alias), trimReference(from),
                type == null ? null : type.name()));
        return this;
    }

    /**
     * 从主表左连接，使用关系标识引用目标表。
     */
    public QueryBuilder leftJoin(String relation) {
        return leftJoin(relation, null);
    }

    /**
     * 从主表左连接，使用指定别名引用目标表。
     */
    public QueryBuilder leftJoin(String relation, String alias) {
        return join(relation, alias, null, JoinType.LEFT);
    }

    /**
     * 从主表内连接，使用关系标识引用目标表。
     */
    public QueryBuilder innerJoin(String relation) {
        return innerJoin(relation, null);
    }

    /**
     * 从主表内连接，使用指定别名引用目标表。
     */
    public QueryBuilder innerJoin(String relation, String alias) {
        return join(relation, alias, null, JoinType.INNER);
    }

    /**
     * 从主表右连接，使用关系标识引用目标表。
     */
    public QueryBuilder rightJoin(String relation) {
        return rightJoin(relation, null);
    }

    /**
     * 从主表右连接，使用指定别名引用目标表。
     */
    public QueryBuilder rightJoin(String relation, String alias) {
        return join(relation, alias, null, JoinType.RIGHT);
    }

    /**
     * 从主表全连接，目标方言须支持 FULL JOIN。
     */
    public QueryBuilder fullJoin(String relation) {
        return fullJoin(relation, null);
    }

    /**
     * 从主表全连接，使用指定别名引用目标表。
     */
    public QueryBuilder fullJoin(String relation, String alias) {
        return join(relation, alias, null, JoinType.FULL);
    }

    /**
     * 追加行过滤条件，可用 {@link Conditions} 构造。
     */
    public QueryBuilder where(FilterNode condition) {
        if (condition == null) {
            throw DslErrors.nullCondition(QueryKeys.WHERE_PATH);
        }
        where.add(condition);
        return this;
    }

    /**
     * 追加分组字段。
     */
    public QueryBuilder groupBy(String... fields) {
        append(draft.groupBy(), fields, QueryKeys.GROUP_BY_PATH);
        return this;
    }

    /**
     * 追加内置或自定义的聚合指标。
     */
    public QueryBuilder metrics(String... metrics) {
        append(draft.metrics(), metrics, QueryKeys.METRICS_PATH);
        return this;
    }

    /**
     * 追加聚合后的过滤条件，指标使用完整名称。
     */
    public QueryBuilder having(FilterNode condition) {
        if (condition == null) {
            throw DslErrors.nullCondition(QueryKeys.HAVING_PATH);
        }
        having.add(condition);
        return this;
    }

    /**
     * 按传入顺序追加升序字段或指标。
     */
    public QueryBuilder orderByAsc(String... fields) {
        return orderBy(fields, false);
    }

    /**
     * 按传入顺序追加降序字段或指标。
     */
    public QueryBuilder orderByDesc(String... fields) {
        return orderBy(fields, true);
    }

    private QueryBuilder orderBy(String[] fields, boolean descending) {
        if (fields == null) {
            throw DslErrors.nullOrderItem(QueryKeys.ORDER_BY_PATH);
        }
        for (String field : fields) {
            draft.orderBy().add(new OrderSpec(trimReference(field), descending));
        }
        return this;
    }

    /**
     * 设置从 1 开始的页码和每页条数。重复调用以最后一次为准。
     */
    public QueryBuilder page(int pageNum, int pageSize) {
        if (pageNum < 1) {
            throw DslErrors.positiveIntegerRequired(QueryKeys.PAGE_NUM, pageNum);
        }
        if (pageSize < 1) {
            throw DslErrors.positiveIntegerRequired(QueryKeys.PAGE_SIZE, pageSize);
        }
        draft.setPageNum(pageNum);
        draft.setPageSize(pageSize);
        return this;
    }

    /**
     * 省略计数查询。默认生成分页前的精确计数。
     */
    public QueryBuilder withoutCount() {
        draft.setCountMode(QueryKeys.COUNT_NONE);
        return this;
    }

    /**
     * 校验结构并返回独立的查询。字段、方言和引擎配置的列表上限在编译时校验。
     */
    public QuerySpec build() {
        draft.setWhere(combine(where));
        draft.setHaving(combine(having));
        return draft.snapshot();
    }

    private static FilterNode combine(List<FilterNode> conditions) {
        if (conditions.isEmpty()) {
            return null;
        }
        return conditions.size() == 1 ? conditions.get(0) : FilterNode.and(conditions);
    }

    private static void append(List<String> target, String[] items, String path) {
        if (items == null) {
            throw DslErrors.stringArrayRequired(path, null);
        }
        for (String item : items) {
            target.add(trimReference(item));
        }
    }
}
