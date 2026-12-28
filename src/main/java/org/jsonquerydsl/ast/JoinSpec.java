package org.jsonquerydsl.ast;

/**
 * 连接项，指定已登记的关系、查询引用名、来源和连接类型。
 */
public final class JoinSpec {

    private final String relation;
    private final String alias;
    private final String from;
    private final String type;

    public JoinSpec(String relation, String alias, String from, String type) {
        this.relation = relation;
        this.alias = alias == null ? relation : alias;
        this.from = from;
        this.type = type;
    }

    public String relation() {
        return relation;
    }

    /**
     * 返回查询中的连接引用名，缺省时为关系标识。
     */
    public String alias() {
        return alias;
    }

    public String from() {
        return from;
    }

    public String type() {
        return type;
    }
}
