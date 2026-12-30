package org.jsonquerydsl.ast;

import org.jsonquerydsl.error.DslAssert;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.internal.QueryKeys;

import java.util.ArrayList;
import java.util.List;

/**
 * 查询的结构化表示。
 */
public class QuerySpec {

    /**
     * 每次查询的连接数上限。
     */
    public static final int MAX_JOINS = 4;
    /**
     * DSL 文本的字符数上限。
     */
    public static final int MAX_DSL_LENGTH = 32768;
    /**
     * 显式选择字段数的默认上限。
     */
    public static final int MAX_SELECT_FIELDS = 30;
    /**
     * 指标数的默认上限。
     */
    public static final int MAX_METRICS = 10;
    /**
     * 分组维度数的默认上限。
     */
    public static final int MAX_GROUP_BY = 10;
    /**
     * 排序项数的默认上限。
     */
    public static final int MAX_ORDER_BY = 10;
    /**
     * 条件树的深度上限，包含嵌套的 {@code EXISTS}。
     */
    public static final int MAX_DEPTH = 8;
    /**
     * {@code IN} 和 {@code NOT_IN} 的取值数量上限。
     */
    public static final int MAX_IN_ITEMS = 200;
    /**
     * 绑定参数总数上限。
     */
    public static final int MAX_PARAMS = 1000;

    private String table;
    private String countMode = QueryKeys.COUNT_EXACT;
    private List<String> select = new ArrayList<>();
    private List<JoinSpec> joins = new ArrayList<>();
    private List<String> groupBy = new ArrayList<>();
    private List<String> metrics = new ArrayList<>();
    private List<OrderSpec> orderBy = new ArrayList<>();
    private FilterNode where;
    private FilterNode having;
    private Integer pageNum;
    private Integer pageSize;

    /**
     * 校验查询结构并复制可变列表和条件树，绑定值保留原对象。
     * 列表上限、字段和方言由引擎在编译时校验。
     */
    public QuerySpec snapshot() {
        QuerySpecValidator.validateStructure(this);
        QuerySpec copy = new QuerySpec();
        copy.table = table;
        copy.countMode = countMode;
        copy.select.addAll(select);
        copy.joins.addAll(joins);
        copy.groupBy.addAll(groupBy);
        copy.metrics.addAll(metrics);
        copy.orderBy.addAll(orderBy);
        copy.where = where == null ? null : where.copy();
        copy.having = having == null ? null : having.copy();
        copy.pageNum = pageNum;
        copy.pageSize = pageSize;
        return copy;
    }

    public String table() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public String countMode() {
        return countMode;
    }

    public void setCountMode(String countMode) {
        DslAssert.isTrue(QueryKeys.COUNT_EXACT.equals(countMode) || QueryKeys.COUNT_NONE.equals(countMode),
                DslMessages.COUNT_MODE_INVALID);
        this.countMode = countMode;
    }

    public List<String> select() {
        return select;
    }

    public void setSelect(List<String> select) {
        this.select = select == null ? new ArrayList<String>() : select;
    }

    public List<JoinSpec> joins() {
        return joins;
    }

    public void setJoins(List<JoinSpec> joins) {
        this.joins = joins == null ? new ArrayList<JoinSpec>() : joins;
    }

    public List<String> groupBy() {
        return groupBy;
    }

    public void setGroupBy(List<String> groupBy) {
        this.groupBy = groupBy == null ? new ArrayList<String>() : groupBy;
    }

    public List<String> metrics() {
        return metrics;
    }

    public void setMetrics(List<String> metrics) {
        this.metrics = metrics == null ? new ArrayList<String>() : metrics;
    }

    public List<OrderSpec> orderBy() {
        return orderBy;
    }

    public void setOrderBy(List<OrderSpec> orderBy) {
        this.orderBy = orderBy == null ? new ArrayList<OrderSpec>() : orderBy;
    }

    public FilterNode where() {
        return where;
    }

    public void setWhere(FilterNode where) {
        this.where = where;
    }

    public FilterNode having() {
        return having;
    }

    public void setHaving(FilterNode having) {
        this.having = having;
    }

    public Integer pageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer pageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    /**
     * 返回应用默认值、分页上限和偏移量校验后的分页参数。
     */
    public PageWindow pageWindow() {
        return PageWindow.of(pageNum, pageSize);
    }
}
