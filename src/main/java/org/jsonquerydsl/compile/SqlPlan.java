package org.jsonquerydsl.compile;

import org.jsonquerydsl.ast.ResultColumn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 保存主查询和计数查询的参数化 SQL、按绑定顺序排列的参数和结果列描述。
 */
public final class SqlPlan {

    private final String sql;
    private final String countSql;
    private final List<Object> parameters;
    private final List<Object> countParameters;
    private final List<ResultColumn> columns;
    private final boolean aggregated;
    private final int pageNum;
    private final int pageSize;
    private final String pageNote;

    /**
     * 保存主查询参数、计数参数和结果列的只读列表快照。
     */
    public SqlPlan(String sql, String countSql, List<Object> parameters, List<Object> countParameters,
                   List<ResultColumn> columns, boolean aggregated, int pageNum, int pageSize, String pageNote) {
        this.sql = sql;
        this.countSql = countSql;
        this.parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
        this.countParameters = Collections.unmodifiableList(new ArrayList<>(countParameters));
        this.columns = Collections.unmodifiableList(new ArrayList<>(columns));
        this.aggregated = aggregated;
        this.pageNum = pageNum;
        this.pageSize = pageSize;
        this.pageNote = pageNote;
    }

    public String sql() {
        return sql;
    }

    public String countSql() {
        return countSql;
    }

    public List<Object> parameters() {
        return parameters;
    }

    public List<Object> countParameters() {
        return countParameters;
    }

    public List<ResultColumn> columns() {
        return columns;
    }

    public boolean aggregated() {
        return aggregated;
    }

    public int pageNum() {
        return pageNum;
    }

    public int pageSize() {
        return pageSize;
    }

    public String pageNote() {
        return pageNote;
    }
}
