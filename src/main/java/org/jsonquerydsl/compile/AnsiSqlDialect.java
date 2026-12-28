package org.jsonquerydsl.compile;

import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.JoinType;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/**
 * 默认方言使用双引号引用业务表别名、保留词和含有特殊字符的标识符。
 */
public final class AnsiSqlDialect implements SqlDialect {

    private static final Pattern SIMPLE_ALIAS = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    // H2 裸标识符不能以 $ 开头。
    private static final Pattern REGULAR_PHYSICAL_NAME = Pattern.compile(
            "(?!\\$)\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*");
    private static final Pattern DELIMITED_IDENTIFIER = Pattern.compile("\"(?:[^\"]|\"\")*\"");
    // H2 常规模式中不能裸写为标识符的关键字。
    private static final Set<String> RESERVED_IDENTIFIERS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "ALL", "AND", "ANY", "ARRAY", "AS", "ASYMMETRIC", "AUTHORIZATION", "BETWEEN",
            "CASE", "CAST", "CHECK", "CONSTRAINT", "CROSS", "CURRENT_CATALOG", "CURRENT_DATE",
            "CURRENT_PATH", "CURRENT_ROLE", "CURRENT_SCHEMA", "CURRENT_TIME", "CURRENT_TIMESTAMP", "CURRENT_USER",
            "DAY", "DEFAULT", "DISTINCT", "ELSE", "END", "EXCEPT", "EXISTS", "FALSE", "FETCH", "FOR", "FOREIGN",
            "FROM", "FULL", "GROUP", "HAVING", "HOUR", "IF", "IN", "INNER", "INTERSECT", "INTERVAL", "IS",
            "JOIN", "KEY", "LEFT", "LIKE", "LIMIT", "LOCALTIME", "LOCALTIMESTAMP", "MINUS", "MINUTE", "MONTH",
            "NATURAL", "NOT", "NULL", "OFFSET", "ON", "OR", "ORDER", "PRIMARY", "QUALIFY", "RIGHT", "ROW", "ROWNUM",
            "SECOND", "SELECT", "SESSION_USER", "SET", "SOME", "SYMMETRIC", "SYSTEM_USER", "TABLE", "TO", "TRUE",
            "UESCAPE", "UNION", "UNIQUE", "UNKNOWN", "USER", "USING", "VALUE", "VALUES", "WHEN", "WHERE",
            "WINDOW", "WITH", "YEAR", "_ROWID_"
    )));

    @Override
    public String quote(String identifier) {
        if (DELIMITED_IDENTIFIER.matcher(identifier).matches()) {
            return identifier;
        }
        return quoteIfNeeded(identifier, REGULAR_PHYSICAL_NAME);
    }

    @Override
    public String quoteTableName(String tableName) {
        StringJoiner qualified = new StringJoiner(".");
        boolean insideQuotes = false;
        int start = 0;
        for (int i = 0; i < tableName.length(); i++) {
            char character = tableName.charAt(i);
            if (character == '"') {
                insideQuotes = !insideQuotes;
            } else if (character == '.' && !insideQuotes) {
                qualified.add(quote(tableName.substring(start, i)));
                start = i + 1;
            }
        }
        return qualified.add(quote(tableName.substring(start))).toString();
    }

    @Override
    public String quoteTableAlias(String alias) {
        return quoteIdentifier(alias);
    }

    @Override
    public String quoteAlias(String alias) {
        return quoteIfNeeded(alias, SIMPLE_ALIAS);
    }

    @Override
    public boolean supportsJoinType(JoinType type) {
        return type != JoinType.FULL;
    }

    @Override
    public String paginationClause() {
        return " LIMIT " + CompileContext.PLACEHOLDER + " OFFSET " + CompileContext.PLACEHOLDER;
    }

    @Override
    public String countExpression() {
        return "COUNT(1)";
    }

    private static String quoteIfNeeded(String identifier, Pattern regularName) {
        if (regularName.matcher(identifier).matches()
                && !RESERVED_IDENTIFIERS.contains(identifier.toUpperCase(Locale.ROOT))) {
            return identifier;
        }
        return quoteIdentifier(identifier);
    }

    private static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }
}
