package org.jsonquerydsl.extension;

import org.jsonquerydsl.DslEngine;
import org.jsonquerydsl.QuerySchemaFixture;
import org.jsonquerydsl.ast.FieldType;
import org.jsonquerydsl.compile.MySqlDialect;
import org.jsonquerydsl.compile.OracleDialect;
import org.jsonquerydsl.compile.PostgreSqlDialect;
import org.jsonquerydsl.compile.SqlPlan;
import org.jsonquerydsl.compile.SqlServerDialect;
import org.jsonquerydsl.compile.SqlTableNaming;
import org.jsonquerydsl.compile.spi.SqlDialect;
import org.jsonquerydsl.schema.JoinType;
import org.jsonquerydsl.schema.QuerySchema;
import org.jsonquerydsl.schema.TableSchema;
import org.jsonquerydsl.schema.memory.InMemoryFieldSchema;
import org.jsonquerydsl.schema.memory.InMemoryQuerySchema;
import org.jsonquerydsl.schema.memory.InMemoryTableSchema;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("extension")
class SqlDialectTest {

    private static final String REPEATED_RELATION = "{\"table\":\"customer\",\"joins\":["
            + "{\"relation\":\"customer_purchases\",\"alias\":\"first\"},"
            + "{\"relation\":\"customer_purchases\",\"alias\":\"second\"}]}";

    @ParameterizedTest
    @CsvSource({
            "T3, T3, t4, t5",
            "t7, t7, t8, t9",
            "customer, customer, t1, t2",
            "temp, temp, t1, t2",
            "t, t, t1, t2",
            ", customer, t1, t2",
            "' ', customer, t1, t2"
    })
    @DisplayName("Numbers JOIN and EXISTS aliases consecutively")
    void query_sequentialAliasDialect_numbersJoinAndExistsAliases(
            String schemaAlias, String rootAlias, String joinAlias, String existsAlias) {
        SqlDialect dialect = new SequentialAliasDialect();
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build(schemaAlias, JoinType.LEFT))
                .dialect(dialect)
                .build();
        String dsl = "{\"table\":\"customer\",\"select\":[\"p.amount\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"from\":\"" + rootAlias
                + "\",\"type\":\"inner\"}],"
                + "\"where\":{\"type\":\"exists\",\"relation\":\"customer_purchases\"},"
                + "\"orderBy\":[\"p.amount\",\"city DESC\"]}";

        SqlPlan plan = engine.query(dsl);

        String root = dialect.quote(rootAlias);
        String joined = dialect.quote(joinAlias);
        String exists = dialect.quote(existsAlias);
        String from = " FROM \"customer\" " + root + " INNER JOIN \"purchase\" " + joined
                + " ON " + root + ".\"id\" = " + joined + ".\"customer_id\""
                + " WHERE EXISTS (SELECT 1 FROM \"purchase\" " + exists + " WHERE "
                + root + ".\"id\" = " + exists + ".\"customer_id\")";
        assertEquals("SELECT " + joined + ".\"amount\" AS \"p.amount\"" + from
                + " ORDER BY " + joined + ".\"amount\" ASC, " + root + ".\"city\" DESC LIMIT ? OFFSET ?", plan.sql());
        assertEquals("SELECT COUNT(*)" + from, plan.countSql());
        assertEquals(Arrays.asList(20, 0L), plan.parameters());
    }

    @Test
    @DisplayName("Uses physical columns for field ordering and aliases for metric ordering")
    void query_columnReferenceOrdering_keepsMetricAliases() {
        DslEngine engine = DslEngine.builder()
                .schema(QuerySchemaFixture.build())
                .dialect(new SequentialAliasDialect())
                .build();
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"groupBy\":[\"city\"],\"metrics\":[\"record_count\"],"
                + "\"where\":{\"type\":\"compare\",\"field\":\"age\",\"op\":\"gte\",\"value\":18},"
                + "\"orderBy\":[\"city\",\"record_count DESC\"]}");

        assertEquals("SELECT \"t\".\"city\" AS \"city\", COUNT(*) AS \"record_count\" FROM \"customer\" \"t\""
                + " WHERE (\"t\".\"age\" >= ?) GROUP BY \"t\".\"city\""
                + " ORDER BY \"t\".\"city\" ASC, \"record_count\" DESC LIMIT ? OFFSET ?", plan.sql());
        assertEquals(Arrays.asList(18, 20, 0L), plan.parameters());
    }

    @Test
    void quoteTableName_qualifiedName_quotesEachPart() {
        SqlDialect dialect = new SequentialAliasDialect();

        assertEquals("\"sales\".\"customer\"", dialect.quoteTableName("sales.customer"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("Quotes qualified MySQL table names in both naming modes and escapes identifiers")
    void query_mysqlQualifiedTable_quotesNamesAndEscapesColumn(boolean businessAliases) {
        TableSchema table = new InMemoryTableSchema(
                "sales.customer",
                "c",
                Collections.singletonList(new InMemoryFieldSchema("id", "customer`id", FieldType.INTEGER, true, true))
        );
        QuerySchema schema = new InMemoryQuerySchema(Collections.singletonList(table), Collections.emptyList());
        SqlTableNaming naming = businessAliases
                ? SqlTableNaming.provided((source, relation, suggested) -> "buyer")
                : SqlTableNaming.GENERATED;
        DslEngine engine = DslEngine.builder().schema(schema).dialect(new MySqlDialect()).tableNaming(naming).build();

        SqlPlan plan = engine.query("{\"table\":\"sales.customer\",\"select\":[\"id\"]}");

        String qualifier = businessAliases ? "`buyer`" : "`c`";
        String from = " FROM `sales`.`customer` " + qualifier;
        assertEquals("SELECT " + qualifier + ".`customer``id` AS `id`" + from + " LIMIT ? OFFSET ?", plan.sql());
        assertEquals("SELECT COUNT(1)" + from, plan.countSql());
    }

    @Test
    @DisplayName("Rejects FULL JOIN in the default and MySQL dialects")
    void query_fullJoin_checksConfiguredDialectCapability() {
        QuerySchema schema = QuerySchemaFixture.build();
        DslEngine mysql = DslEngine.builder().schema(schema).dialect(new MySqlDialect()).build();
        DslEngine defaultDialect = DslEngine.builder().schema(schema).build();
        DslEngine custom = DslEngine.builder().schema(schema).dialect(new SequentialAliasDialect()).build();
        String dsl = "{\"table\":\"customer\",\"select\":[\"id\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"type\":\"FULL\"}]}";
        String error = "Join type \"FULL\" for relation \"customer_purchases\" is not supported by the configured SQL dialect.";

        assertEquals(error, assertThrows(IllegalArgumentException.class, () -> mysql.query(dsl)).getMessage());
        assertEquals(error, assertThrows(IllegalArgumentException.class, () -> defaultDialect.query(dsl)).getMessage());
        assertEquals("SELECT \"t\".\"id\" AS \"id\" FROM \"customer\" \"t\" FULL JOIN \"purchase\" \"t1\""
                + " ON \"t\".\"id\" = \"t1\".\"customer_id\" LIMIT ? OFFSET ?", custom.query(dsl).sql());
    }

    static Stream<Arguments> fullJoinDialects() {
        return Stream.of(
                Arguments.of(new PostgreSqlDialect(), "\"sales\".\"Order\"", "\"a\"\"b]\"", " LIMIT ? OFFSET ?"),
                Arguments.of(new OracleDialect(), "\"sales\".\"Order\"", "\"a\"\"b]\"", " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY"),
                Arguments.of(new SqlServerDialect(), "[sales].[Order]", "[a\"b]]]", " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY")
        );
    }

    @ParameterizedTest
    @MethodSource("fullJoinDialects")
    void quotesIdentifiersAndPaginatesFullJoins(SqlDialect dialect, String qualified, String escaped, String page) {
        assertEquals(qualified, dialect.quoteTableName("sales.Order"));
        assertEquals(escaped, dialect.quote("a\"b]"));
        DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).dialect(dialect).build();
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"select\":[\"p.amount\"],"
                + "\"joins\":[{\"relation\":\"customer_purchases\",\"alias\":\"p\",\"type\":\"FULL\"}],"
                + "\"orderBy\":[\"p.amount\"]}");

        String amount = dialect.quote("t1") + "." + dialect.quote("amount");
        String from = " FROM " + dialect.quote("customer") + " " + dialect.quote("t")
                + " FULL JOIN " + dialect.quote("purchase") + " " + dialect.quote("t1")
                + " ON " + dialect.quote("t") + "." + dialect.quote("id") + " = "
                + dialect.quote("t1") + "." + dialect.quote("customer_id");
        assertEquals("SELECT " + amount + " AS " + dialect.quote("p.amount") + from
                + " ORDER BY " + dialect.quote("p.amount") + " ASC" + page, plan.sql());
        assertEquals("SELECT COUNT(1)" + from, plan.countSql());
    }

    @Test
    void sqlServerNamesDerivedColumnsAndAddsDefaultOrderingOnlyToThePage() {
        DslEngine engine = DslEngine.builder().schema(QuerySchemaFixture.build()).dialect(new SqlServerDialect()).build();
        SqlPlan plan = engine.query("{\"table\":\"customer\",\"metrics\":[\"sum:age\",\"avg:age\",\"min:age\"]}");

        assertEquals("SELECT SUM(CAST([t].[age] AS DECIMAL(38, 0))) AS [sum:age], "
                + "AVG(CAST([t].[age] AS DECIMAL(38, 0))) AS [avg:age], MIN([t].[age]) AS [min:age]"
                + " FROM [customer] [t] ORDER BY (SELECT NULL) OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", plan.sql());
        assertEquals(Arrays.asList(0L, 20), plan.parameters());
        assertEquals("SELECT COUNT(1) FROM (SELECT COUNT(1) AS [n] FROM [customer] [t]) dsl_cnt", plan.countSql());
    }

    @Test
    void query_providedNaming_rejectsDuplicateAlias() {
        DslEngine engine = engineWithNaming(SqlTableNaming.provided((table, relation, suggested) -> table.alias()));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.query(REPEATED_RELATION));

        assertEquals("SQL table qualifier \"p\" is already in use. Use distinct aliases for repeated table references.",
                error.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"two names", "sales.p"})
    void query_providedNaming_rejectsInvalidAlias(String alias) {
        DslEngine engine = engineWithNaming(SqlTableNaming.provided((table, relation, suggested) -> alias));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> engine.query("{\"table\":\"customer\"}"));

        assertEquals("SQL alias \"" + alias + "\" for table \"customer\" must be a single identifier matching "
                + "[A-Za-z_][A-Za-z0-9_]*.", error.getMessage());
    }

    private static DslEngine engineWithNaming(SqlTableNaming naming) {
        return DslEngine.builder().schema(QuerySchemaFixture.build()).tableNaming(naming).build();
    }

    private static final class SequentialAliasDialect implements SqlDialect {

        @Override
        public String quote(String identifier) {
            return "\"" + identifier + "\"";
        }

        @Override
        public String paginationClause() {
            return " LIMIT ? OFFSET ?";
        }

        @Override
        public String countExpression() {
            return "COUNT(*)";
        }

        @Override
        public boolean orderByUsesColumnRef() {
            return true;
        }

        @Override
        public boolean usesSequentialTableAliases() {
            return true;
        }
    }
}
