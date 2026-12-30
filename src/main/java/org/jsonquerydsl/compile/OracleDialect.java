package org.jsonquerydsl.compile;

/**
 * Oracle 12c 及以上版本。标识符保留大小写，未加引号建表时应在元数据中填写大写物理名称。
 */
public final class OracleDialect extends OffsetFetchDialect {

    @Override
    public String quote(String identifier) {
        return AnsiSqlDialect.quoteIdentifier(identifier);
    }
}
