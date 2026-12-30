package org.jsonquerydsl.compile;

import org.jsonquerydsl.error.DslErrors;
import org.jsonquerydsl.error.DslMessages;
import org.jsonquerydsl.schema.RelationSchema;
import org.jsonquerydsl.schema.TableSchema;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * SQL 编译时的表命名方式。
 */
public final class SqlTableNaming {

    /**
     * 按编译器的默认规则分配表别名。
     */
    public static final SqlTableNaming GENERATED = new SqlTableNaming(null);
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final AliasProvider provider;

    private SqlTableNaming(AliasProvider provider) {
        this.provider = provider;
    }

    /**
     * 由业务端为每个表实例提供 SQL 别名。
     */
    public static SqlTableNaming provided(AliasProvider provider) {
        return new SqlTableNaming(Objects.requireNonNull(provider, DslMessages.ALIAS_PROVIDER_REQUIRED));
    }

    boolean usesBusinessAliases() {
        return provider != null;
    }

    String alias(TableSchema table, RelationSchema relation, String suggestedAlias) {
        if (provider == null) {
            return suggestedAlias;
        }
        String alias = provider.alias(table, relation, suggestedAlias);
        if (alias == null || !IDENTIFIER.matcher(alias).matches()) {
            throw DslErrors.invalidSqlTableAlias(table.name(), alias);
        }
        return alias;
    }

    /**
     * 为编译器解析出的表实例提供别名。
     */
    @FunctionalInterface
    public interface AliasProvider {

        /**
         * 返回一个由字母、数字及下划线组成的名称，以字母或下划线开头。
         * 主表的 {@code relation} 为 {@code null}。返回 {@code suggestedAlias} 可使用默认别名。
         */
        String alias(TableSchema table, RelationSchema relation, String suggestedAlias);
    }
}
