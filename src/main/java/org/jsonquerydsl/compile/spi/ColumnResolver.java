package org.jsonquerydsl.compile.spi;

/**
 * 将字段标识解析为带表限定名的 SQL 列引用。
 */
public interface ColumnResolver {

    /**
     * 解析字段标识为 SQL 列引用（如 {@code t.col}）；字段不存在即报错。
     */
    String columnRef(String fieldId);
}
