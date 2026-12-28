package org.jsonquerydsl.ast;

/**
 * 排序字段和方向。默认升序。
 */
public final class OrderSpec {

    private final String field;
    private final boolean desc;

    public OrderSpec(String field, boolean desc) {
        this.field = field;
        this.desc = desc;
    }

    public String field() {
        return field;
    }

    public boolean desc() {
        return desc;
    }
}
